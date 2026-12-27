import SwiftUI

private enum LocaPalette {
    static let obsidian = Color(red: 9/255, green: 9/255, blue: 11/255)
    static let surface = Color(red: 17/255, green: 17/255, blue: 20/255)
    static let elevated = Color(red: 24/255, green: 24/255, blue: 28/255)
    static let hairline = Color.white.opacity(0.10)
    static let violet = Color(red: 139/255, green: 92/255, blue: 246/255)
    static let violetBright = Color(red: 167/255, green: 139/255, blue: 250/255)
    static let emerald = Color(red: 16/255, green: 185/255, blue: 129/255)
    static let textPrimary = Color(red: 250/255, green: 250/255, blue: 250/255)
    static let textSecondary = Color(red: 161/255, green: 161/255, blue: 170/255)
}

@main
struct LocaApp: App {
    @StateObject private var api = LocaAPIClient()

    var body: some Scene {
        WindowGroup {
            Group {
                if api.isAuthenticated {
                    DashboardView(api: api)
                } else {
                    LoginView(api: api)
                }
            }
            .preferredColorScheme(.dark)
            .tint(LocaPalette.violet)
        }
    }
}

struct LoginView: View {
    @ObservedObject var api: LocaAPIClient
    @State private var email = "demo@loca.app"
    @State private var password = "Password123!"

    var body: some View {
        ZStack {
            // Ambient HorizonX-style obsidian shader backdrop
            LocaPalette.obsidian.ignoresSafeArea()
            RadialGradient(
                colors: [LocaPalette.violet.opacity(0.28), .clear],
                center: .topLeading,
                startRadius: 20,
                endRadius: 360
            )
            .ignoresSafeArea()

            VStack(spacing: 20) {
                HStack(spacing: 6) {
                    Circle()
                        .fill(LocaPalette.emerald)
                        .frame(width: 6, height: 6)
                    Text("LOCA SAFETY NETWORK")
                        .font(.system(size: 10, weight: .bold))
                        .tracking(0.8)
                        .foregroundColor(LocaPalette.emerald)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(LocaPalette.emerald.opacity(0.12))
                .overlay(Capsule().stroke(LocaPalette.emerald.opacity(0.32), lineWidth: 1))
                .clipShape(Capsule())

                ZStack {
                    RoundedRectangle(cornerRadius: 22, style: .continuous)
                        .fill(
                            LinearGradient(
                                colors: [LocaPalette.violetBright, LocaPalette.violet],
                                startPoint: .topLeading,
                                endPoint: .bottomTrailing
                            )
                        )
                        .frame(width: 72, height: 72)
                    Image(systemName: "location.fill")
                        .font(.system(size: 30, weight: .bold))
                        .foregroundColor(.white)
                }

                VStack(spacing: 4) {
                    Text("LOCA")
                        .font(.system(size: 34, weight: .black))
                        .tracking(3)
                        .foregroundColor(LocaPalette.textPrimary)
                    Text("Native iOS Safety Client")
                        .font(.subheadline)
                        .foregroundColor(LocaPalette.textSecondary)
                }

                VStack(spacing: 12) {
                    TextField("Email", text: $email)
                        .textInputAutocapitalization(.never)
                        .keyboardType(.emailAddress)
                        .padding(14)
                        .background(LocaPalette.elevated)
                        .foregroundColor(LocaPalette.textPrimary)
                        .cornerRadius(14)
                        .overlay(
                            RoundedRectangle(cornerRadius: 14)
                                .stroke(LocaPalette.hairline, lineWidth: 1)
                        )

                    SecureField("Password", text: $password)
                        .padding(14)
                        .background(LocaPalette.elevated)
                        .foregroundColor(LocaPalette.textPrimary)
                        .cornerRadius(14)
                        .overlay(
                            RoundedRectangle(cornerRadius: 14)
                                .stroke(LocaPalette.hairline, lineWidth: 1)
                        )

                    Button {
                        Task { await api.login(email: email, password: password) }
                    } label: {
                        Text("Log In")
                            .font(.system(size: 15, weight: .bold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(LocaPalette.violet)
                            .foregroundColor(.white)
                            .clipShape(Capsule())
                    }
                    .padding(.top, 4)

                    if !api.statusMessage.isEmpty {
                        Text(api.statusMessage)
                            .font(.footnote)
                            .foregroundColor(LocaPalette.textSecondary)
                    }
                }
                .padding(20)
                .background(LocaPalette.surface.opacity(0.92))
                .cornerRadius(24)
                .overlay(
                    RoundedRectangle(cornerRadius: 24)
                        .stroke(LocaPalette.violet.opacity(0.4), lineWidth: 1)
                )
            }
            .padding(24)
        }
    }
}

struct DashboardView: View {
    @ObservedObject var api: LocaAPIClient

    var body: some View {
        NavigationView {
            ZStack {
                LocaPalette.obsidian.ignoresSafeArea()
                VStack(spacing: 18) {
                    VStack(spacing: 8) {
                        Text("Welcome, \(api.userName)")
                            .font(.title2.bold())
                            .foregroundColor(LocaPalette.textPrimary)
                        Text("Member ID: \(api.memberId)")
                            .font(.subheadline.monospaced())
                            .foregroundColor(LocaPalette.violetBright)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(24)
                    .background(LocaPalette.surface)
                    .cornerRadius(22)
                    .overlay(
                        RoundedRectangle(cornerRadius: 22)
                            .stroke(LocaPalette.hairline, lineWidth: 1)
                    )

                    Button(role: .destructive) {
                        api.logout()
                    } label: {
                        Text("Log Out")
                            .font(.system(size: 15, weight: .semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(LocaPalette.elevated)
                            .cornerRadius(16)
                            .overlay(
                                RoundedRectangle(cornerRadius: 16)
                                    .stroke(Color.red.opacity(0.35), lineWidth: 1)
                            )
                    }
                    Spacer()
                }
                .padding(20)
            }
            .navigationTitle("Loca Safety")
        }
    }
}
