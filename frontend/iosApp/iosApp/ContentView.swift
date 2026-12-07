import SwiftUI
import GoogleSignIn
import ComposeApp

struct ContentView: View {

    var body: some View {
        // Full-screen Compose UI — login screen is now rendered by Compose
        MainViewControllerRepresentable()
            .ignoresSafeArea()
            .onAppear {
                setupGoogleSignInBridge()
            }
    }

    /// Registers the Google Sign-In handler so Kotlin can trigger it from Compose
    private func setupGoogleSignInBridge() {
        IosGoogleSignInBridge.shared.onGoogleSignInRequested = {
            guard let windowScene = UIApplication.shared.connectedScenes.first as? UIWindowScene,
                  let rootViewController = windowScene.windows.first?.rootViewController else {
                IosGoogleSignInBridge.shared.completeWithError()
                return
            }

            GIDSignIn.sharedInstance.signIn(withPresenting: rootViewController) { signInResult, error in
                if let error = error {
                    print("Google Sign-In error: \(error.localizedDescription)")
                    IosGoogleSignInBridge.shared.completeWithError()
                    return
                }

                guard let result = signInResult,
                      let idToken = result.user.idToken?.tokenString else {
                    IosGoogleSignInBridge.shared.completeWithError()
                    return
                }

                // Pass the token back to Kotlin
                IosGoogleSignInBridge.shared.completeWithToken(idToken: idToken)
            }
        }
    }
}

struct MainViewControllerRepresentable: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        return MainViewControllerKt.MainViewController()
    }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
