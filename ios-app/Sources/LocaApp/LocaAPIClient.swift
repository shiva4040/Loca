import Foundation

final class LocaAPIClient: ObservableObject {
    static let baseURL = "https://loca-fm4y.onrender.com/api"
    static let wsURL = URL(string: "wss://loca-fm4y.onrender.com/ws")!

    @Published var isAuthenticated = false
    @Published var userName = ""
    @Published var memberId = ""
    @Published var statusMessage = "Ready"

    private var accessToken: String?
    private var webSocketTask: URLSessionWebSocketTask?

    func login(email: String, password: String) async {
        guard let url = URL(string: "\(Self.baseURL)/auth/login") else { return }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.httpBody = try? JSONSerialization.data(withJSONObject: ["email": email, "password": password])

        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            guard (resp as? HTTPURLResponse)?.statusCode == 200,
                  let json = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let payload = json["data"] as? [String: Any],
                  let user = payload["user"] as? [String: Any],
                  let token = payload["accessToken"] as? String else {
                await MainActor.run { self.statusMessage = "Login failed" }
                return
            }
            await MainActor.run {
                self.accessToken = token
                self.userName = user["name"] as? String ?? "User"
                self.memberId = user["memberId"] as? String ?? ""
                self.isAuthenticated = true
                self.statusMessage = "Connected to Loca"
            }
        } catch {
            await MainActor.run { self.statusMessage = error.localizedDescription }
        }
    }

    func connectCircleWebSocket(circleId: String) {
        guard let token = accessToken else { return }
        let task = URLSession.shared.webSocketTask(with: Self.wsURL)
        self.webSocketTask = task
        task.resume()

        let sub: [String: String] = [
            "type": "SUBSCRIBE_CIRCLE",
            "circleId": circleId,
            "token": token
        ]
        if let data = try? JSONSerialization.data(withJSONObject: sub),
           let text = String(data: data, encoding: .utf8) {
            task.send(.string(text)) { _ in }
        }
    }

    func logout() {
        webSocketTask?.cancel(with: .goingAway, reason: nil)
        accessToken = nil
        isAuthenticated = false
    }
}
