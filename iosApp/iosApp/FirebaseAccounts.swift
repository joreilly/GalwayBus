import AuthenticationServices
import FirebaseAuth
import FirebaseCore
import FirebaseFirestore
import GoogleSignIn
import Shared
import UIKit

/// Google and Apple sign-in with Firebase Auth, and saved stops in Firestore, as in the Android app's
/// FirebaseAccounts: one document per user, which firestore.rules lets only that user read or write.
final class FirebaseAccounts: AccountBridge {
    /// Nil when the app was built without GoogleService-Info.plist, and so has no Firebase project
    /// to sign in to.
    static let shared: FirebaseAccounts? = {
        guard let path = Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist"),
              let options = FirebaseOptions(contentsOfFile: path),
              let clientID = options.clientID
        else { return nil }
        // Google's SDK stops the app if it has no way back from the sign-in page
        guard canReturn(from: clientID) else {
            print("GalwayBus: GOOGLE_REVERSED_CLIENT_ID in Config.xcconfig doesn't match GoogleService-Info.plist")
            return nil
        }
        FirebaseApp.configure(options: options)
        GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: clientID)
        return FirebaseAccounts()
    }()

    private static let deleteTimeout: TimeInterval = 15

    private let auth = Auth.auth()
    // Not the default database, which this Google Cloud project has had in the US since App Engine days.
    private let users = Firestore.firestore(database: "galwaybus-users").collection("users")

    private var onAccountChange: (Account?) -> Void = { _ in }
    private var appleSignIn: AppleSignIn?

    private init() {}

    private static func canReturn(from clientID: String) -> Bool {
        let scheme = clientID.split(separator: ".").reversed().joined(separator: ".")
        let types = Bundle.main.object(forInfoDictionaryKey: "CFBundleURLTypes") as? [[String: Any]] ?? []
        return types.contains { ($0["CFBundleURLSchemes"] as? [String])?.contains(scheme) == true }
    }

    func currentAccount() -> Account? {
        auth.currentUser.map(account)
    }

    func observeAccount(onChange: @escaping (Account?) -> Void) {
        onAccountChange = onChange
        _ = auth.addStateDidChangeListener { [weak self] _, user in
            onChange(user.flatMap { self?.account($0) })
        }
    }

    func signIn(provider: SignInProvider, onResult: @escaping (AccountResult) -> Void) {
        withCredential(from: provider, onResult) { credential, _ in
            self.auth.signIn(with: credential) { _, error in
                // Apple gives the name only once, and it can be saved after the state listener has run
                if error == nil { self.onAccountChange(self.currentAccount()) }
                onResult(self.result(error))
            }
        }
    }

    func signOut() -> String? {
        do {
            try auth.signOut()
        } catch {
            return error.localizedDescription
        }
        // So the next sign-in asks which account to use
        GIDSignIn.sharedInstance.signOut()
        return nil
    }

    func deleteAccount(onResult: @escaping (AccountResult) -> Void) {
        guard let user = auth.currentUser else { return onResult(.failed) }
        // Firebase only deletes a user who signed in recently, so confirm who it is before touching
        // anything: otherwise the stops could be gone and the account still there.
        withCredential(from: provider(of: user), onResult) { credential, appleCode in
            user.reauthenticate(with: credential) { _, error in
                if let error { return onResult(self.result(error)) }
                self.deleteStops(of: user) { result in
                    guard result == .done else { return onResult(result) }
                    self.revokeApple(appleCode) {
                        user.delete { error in
                            if error == nil { GIDSignIn.sharedInstance.signOut() }
                            onResult(self.result(error))
                        }
                    }
                }
            }
        }
    }

    private func deleteStops(of user: User, onResult: @escaping (AccountResult) -> Void) {
        var finished = false
        func finish(_ result: AccountResult) {
            if finished { return }
            finished = true
            onResult(result)
        }
        users.document(user.uid).delete { finish(self.result($0)) }
        // Offline, Firestore would wait for a signal for ever
        DispatchQueue.main.asyncAfter(deadline: .now() + Self.deleteTimeout) { finish(.offline) }
    }

    /// Apple requires this when an account is deleted: it takes the app off the user's list of apps
    /// that use their Apple Account. The user asked for the account to go, so it does so regardless.
    private func revokeApple(_ code: String?, then: @escaping () -> Void) {
        guard let code else { return then() }
        auth.revokeToken(withAuthorizationCode: code) { error in
            if let error = error as NSError? {
                print("GalwayBus: couldn't revoke Apple's token: \(error.domain) \(error.code)")
            }
            then()
        }
    }

    private func provider(of user: User) -> SignInProvider {
        // Someone who has used both has to confirm with Apple, to have its token revoked
        user.providerData.contains { $0.providerID == "apple.com" } ? .apple : .google
    }

    /// Asks the user who they are, then passes that to `action`, along with Apple's authorization
    /// code if there is one; `onResult` hears only of failure.
    private func withCredential(
        from provider: SignInProvider,
        _ onResult: @escaping (AccountResult) -> Void,
        action: @escaping (AuthCredential, String?) -> Void
    ) {
        if provider == .apple {
            guard let window = Self.topViewController()?.view.window else { return onResult(.failed) }
            let request = AppleSignIn(window: window) { [weak self] outcome in
                self?.appleSignIn = nil
                switch outcome {
                case .success(let apple): action(apple.credential, apple.code)
                case .failure(let error): onResult(self?.result(error) ?? .failed)
                }
            }
            appleSignIn = request // the system doesn't keep it
            request.start()
        } else {
            withGoogleCredential(onResult) { action($0, nil) }
        }
    }

    private func withGoogleCredential(
        _ onResult: @escaping (AccountResult) -> Void,
        action: @escaping (AuthCredential) -> Void
    ) {
        guard let presenter = Self.topViewController() else { return onResult(.failed) }
        GIDSignIn.sharedInstance.signIn(withPresenting: presenter) { signIn, error in
            if let error { return onResult(self.result(error)) }
            guard let user = signIn?.user, let idToken = user.idToken?.tokenString else {
                return onResult(.failed)
            }
            action(GoogleAuthProvider.credential(withIDToken: idToken, accessToken: user.accessToken.tokenString))
        }
    }

    private static func topViewController() -> UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let scene = scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
        var top = scene?.keyWindow?.rootViewController
        while let next = top?.presentedViewController, !next.isBeingDismissed { top = next }
        return top
    }

    private func result(_ error: Error?) -> AccountResult {
        guard let error = error as NSError? else { return .done }
        if error.domain == kGIDSignInErrorDomain, error.code == GIDSignInError.canceled.rawValue {
            return .cancelled
        }
        if error.domain == ASAuthorizationError.errorDomain, error.code == ASAuthorizationError.canceled.rawValue {
            return .cancelled
        }
        if error.domain == AuthErrorDomain, error.code == AuthErrorCode.accountExistsWithDifferentCredential.rawValue {
            return .otherProvider
        }
        print("GalwayBus: account action failed: \(error.domain) \(error.code)")
        let offline = error.domain == NSURLErrorDomain
            || (error.domain == AuthErrorDomain && error.code == AuthErrorCode.networkError.rawValue)
            || (error.userInfo[NSUnderlyingErrorKey] as? NSError)?.domain == NSURLErrorDomain
        return offline ? .offline : .failed
    }

    func observeFavourites(
        uid: String,
        onChange: @escaping (RemoteFavourites) -> Void,
        onError: @escaping (String) -> Void
    ) -> () -> Void {
        // Metadata changes too: that is how we hear that our own writes have reached the server
        let registration = users.document(uid).addSnapshotListener(includeMetadataChanges: true) { snapshot, error in
            if let error {
                onError(error.localizedDescription)
            } else if let snapshot {
                let stops = snapshot.get("favourites") as? [Any]
                onChange(RemoteFavourites(
                    stops: stops?.compactMap(Self.favouriteStop),
                    fromServer: !snapshot.metadata.isFromCache,
                    hasPendingWrites: snapshot.metadata.hasPendingWrites
                ))
            }
        }
        return { registration.remove() }
    }

    func saveFavourites(uid: String, stops: [FavouriteStop], onDone: @escaping (String?) -> Void) {
        users.document(uid).setData([
            "favourites": stops.map { ["stopRef": $0.stopRef, "name": $0.name, "stopId": $0.stopId] },
            "updatedAt": FieldValue.serverTimestamp()
        ]) { onDone($0?.localizedDescription) }
    }

    private static func favouriteStop(_ value: Any) -> FavouriteStop? {
        guard let fields = value as? [String: Any], let stopRef = fields["stopRef"] as? String else { return nil }
        return FavouriteStop(
            stopRef: stopRef,
            name: fields["name"] as? String ?? "",
            stopId: fields["stopId"] as? String ?? ""
        )
    }

    private func account(_ user: User) -> Account {
        Account(
            uid: user.uid,
            email: user.email,
            name: user.displayName,
            // Google's default is 96px, which is soft at the size the account sheet shows it
            photoUrl: user.photoURL?.absoluteString.replacingOccurrences(of: "=s96-c", with: "=s192-c"),
            provider: provider(of: user)
        )
    }
}
