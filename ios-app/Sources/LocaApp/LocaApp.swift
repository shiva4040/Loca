import SwiftUI

@main
struct LocaApp: App {
    @StateObject private var api = LocaAPIClient()

    var body: some Scene {
        WindowGroup {
            if api.isAuthenticated {
                DashboardView(api: api)
            } else {
                LoginView(api: api)
            }
        }
    }
}

struct LoginView: View {
    @ObservedObject var api: LocaAPIClient
    @State private var email = "demo@loca.app"
    @State private var password = "Password123!"

    var body: some View {
        VStack(spacing: 16) {
            Image(systemName: "location.circle.fill")
                .font(.system(size: 56))
                .foregroundColor(.green)
            Text("LOCA")
                .font(.largeTitle.bold())
            Text("Native iOS Safety Client")
                .foregroundColor(.secondary)

            TextField("Email", text: $email)
                .textFieldStyle(.roundedBorder)
                .autocapitalization(.none)
            SecureField("Password", text: $password)
                .textFieldStyle(.roundedBorder)

            Button("Log In") {
                Task { await api.login(email: email, password: password) }
            }
            .buttonStyle(.borderedProminent)

            Text(api.statusMessage)
                .font(.footnote)
                .foregroundColor(.secondary)
        }
        .padding(24)
    }
}

struct DashboardView: View {
    @ObservedObject var api: LocaAPIClient

    var body: some View {
        NavigationView {
            VStack(spacing: 18) {
                Text("Welcome, \(api.userName)")
                    .font(.title2.bold())
                Text("Member ID: \(api.memberId)")
                    .font(.subheadline)
                    .foregroundColor(.secondary)
                Button("Log Out", role: .destructive) {
                    api.logout()
                }
                .buttonStyle(.bordered)
            }
            .navigationTitle("Loca Safety")
        }
    }
}
