import AuthenticationServices
import CryptoKit
import FirebaseAuth
import UIKit

/// One request to sign in with Apple. Has to be kept until it completes.
final class AppleSignIn: NSObject, ASAuthorizationControllerDelegate, ASAuthorizationControllerPresentationContextProviding {
    struct Success {
        let credential: AuthCredential
        /// Exchanged for the token that is revoked if the account is being deleted.
        let code: String?
    }

    private let window: UIWindow
    private let completion: (Result<Success, Error>) -> Void
    /// Ties Apple's answer to this request, so that an old one can't be used again.
    private let nonce = UUID().uuidString + UUID().uuidString

    init(window: UIWindow, completion: @escaping (Result<Success, Error>) -> Void) {
        self.window = window
        self.completion = completion
    }

    func start() {
        let request = ASAuthorizationAppleIDProvider().createRequest()
        request.requestedScopes = [.fullName, .email]
        request.nonce = SHA256.hash(data: Data(nonce.utf8)).map { String(format: "%02x", $0) }.joined()
        let controller = ASAuthorizationController(authorizationRequests: [request])
        controller.delegate = self
        controller.presentationContextProvider = self
        controller.performRequests()
    }

    func presentationAnchor(for controller: ASAuthorizationController) -> ASPresentationAnchor { window }

    func authorizationController(
        controller: ASAuthorizationController,
        didCompleteWithAuthorization authorization: ASAuthorization
    ) {
        guard let apple = authorization.credential as? ASAuthorizationAppleIDCredential,
              let token = apple.identityToken.flatMap({ String(data: $0, encoding: .utf8) })
        else { return completion(.failure(ASAuthorizationError(.invalidResponse))) }
        completion(.success(Success(
            credential: OAuthProvider.appleCredential(withIDToken: token, rawNonce: nonce, fullName: apple.fullName),
            code: apple.authorizationCode.flatMap { String(data: $0, encoding: .utf8) }
        )))
    }

    func authorizationController(controller: ASAuthorizationController, didCompleteWithError error: Error) {
        completion(.failure(error))
    }
}
