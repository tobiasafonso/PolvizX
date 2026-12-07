import SwiftUI
import FirebaseCore // 1. IMPORTA ESTO (Si no sale, agrega pod 'FirebaseCore' al Podfile)
import ComposeApp   // Tu código compartido

@main
struct iOSApp: App {
    
    // 2. AGREGA ESTE BLOQUE INIT
    // Se ejecuta milisegundos antes de que la app dibuje la primera pantalla.
    init() {
        FirebaseApp.configure()
        print("🔥 Firebase iOS Configurado")
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
