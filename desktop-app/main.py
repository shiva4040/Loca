import json
import threading
import tkinter as tk
from tkinter import ttk
import httpx

BACKEND_URL = "https://loca-fm4y.onrender.com/api"


class LocaDesktopApp:
    def __init__(self, root: tk.Tk) -> None:
        self.root = root
        self.root.title("LOCA — Native Desktop Safety Console")
        self.root.geometry("520x460")
        self.root.configure(bg="#09090b")
        self.access_token: str | None = None

        self.status_var = tk.StringVar(value="Ready · Connected to Render")
        self.email_var = tk.StringVar(value="demo@loca.app")
        self.pass_var = tk.StringVar(value="Password123!")

        self._build_login_ui()

    def _build_login_ui(self) -> None:
        for w in self.root.winfo_children():
            w.destroy()

        frame = tk.Frame(self.root, bg="#111114", padx=28, pady=28, highlightbackground="#27272a", highlightthickness=1)
        frame.place(relx=0.5, rely=0.5, anchor="center", width=400)

        tk.Label(frame, text="LOCA", font=("Segoe UI", 22, "bold"), fg="#10b981", bg="#111114").pack(anchor="w")
        tk.Label(frame, text="Native Desktop Safety Client", font=("Segoe UI", 10), fg="#a1a1aa", bg="#111114").pack(anchor="w", pady=(0, 18))

        tk.Label(frame, text="Email", font=("Segoe UI", 9), fg="#e4e4e7", bg="#111114").pack(anchor="w")
        ttk.Entry(frame, textvariable=self.email_var).pack(fill="x", pady=(4, 12))

        tk.Label(frame, text="Password", font=("Segoe UI", 9), fg="#e4e4e7", bg="#111114").pack(anchor="w")
        ttk.Entry(frame, textvariable=self.pass_var, show="*").pack(fill="x", pady=(4, 16))

        tk.Button(
            frame,
            text="Sign In",
            command=self._start_login,
            bg="#10b981",
            fg="#04130d",
            font=("Segoe UI", 10, "bold"),
            relief="flat",
            pady=8,
        ).pack(fill="x")

        tk.Label(frame, textvariable=self.status_var, font=("Segoe UI", 9), fg="#a1a1aa", bg="#111114", wraplength=340).pack(pady=(14, 0))

    def _start_login(self) -> None:
        self.status_var.set("Signing in...")
        threading.Thread(target=self._do_login, daemon=True).start()

    def _do_login(self) -> None:
        try:
            with httpx.Client(timeout=30.0) as client:
                r = client.post(
                    f"{BACKEND_URL}/auth/login",
                    json={"email": self.email_var.get().strip(), "password": self.pass_var.get()},
                )
            if r.status_code == 200:
                data = r.json()["data"]
                self.access_token = data["accessToken"]
                user = data["user"]
                self.root.after(0, lambda: self._build_dashboard_ui(user))
            else:
                self.root.after(0, lambda: self.status_var.set(f"Login failed ({r.status_code})"))
        except Exception as exc:
            self.root.after(0, lambda: self.status_var.set(f"Error: {exc}"))

    def _build_dashboard_ui(self, user: dict) -> None:
        for w in self.root.winfo_children():
            w.destroy()

        frame = tk.Frame(self.root, bg="#111114", padx=28, pady=28, highlightbackground="#27272a", highlightthickness=1)
        frame.place(relx=0.5, rely=0.5, anchor="center", width=440)

        tk.Label(frame, text=f"Welcome, {user.get('name', 'User')}", font=("Segoe UI", 18, "bold"), fg="#fafafa", bg="#111114").pack(anchor="w")
        tk.Label(frame, text=f"Member ID: {user.get('memberId', 'N/A')}", font=("Consolas", 10), fg="#10b981", bg="#111114").pack(anchor="w", pady=(4, 16))
        tk.Label(frame, text=f"Backend: {BACKEND_URL}", font=("Segoe UI", 9), fg="#a1a1aa", bg="#111114").pack(anchor="w", pady=(0, 18))

        tk.Button(
            frame,
            text="Log Out",
            command=self._logout,
            bg="#ef4444",
            fg="#ffffff",
            font=("Segoe UI", 10, "bold"),
            relief="flat",
            pady=7,
        ).pack(fill="x")

    def _logout(self) -> None:
        self.access_token = None
        self.status_var.set("Logged out")
        self._build_login_ui()


if __name__ == "__main__":
    app_root = tk.Tk()
    LocaDesktopApp(app_root)
    app_root.mainloop()
