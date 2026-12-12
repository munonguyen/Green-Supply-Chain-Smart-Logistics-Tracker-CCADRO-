// Browser sessions stay in HttpOnly cookies. Never put passwords/tokens in localStorage.
let csrf;
async function request(path, { method = "GET", body, form, signal } = {}) {
  const headers = {};
  if (method !== "GET") {
    if (!csrf) {
      const response = await fetch("/api/auth/csrf", {
        credentials: "same-origin",
      });
      if (!response.ok) throw new Error("Không lấy được mã bảo vệ phiên");
      csrf = await response.json();
    }
    headers[csrf.headerName] = csrf.token;
    headers["Content-Type"] = form
      ? "application/x-www-form-urlencoded"
      : "application/json";
  }
  const response = await fetch("/api" + path, {
    method,
    headers,
    credentials: "same-origin",
    signal,
    body:
      body == null
        ? undefined
        : form
          ? new URLSearchParams(body)
          : JSON.stringify(body),
  });
  if (response.status === 204) return null;
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(
      data.message ||
        (response.status === 401
          ? "Phiên đăng nhập đã hết hạn hoặc thông tin đăng nhập chưa đúng"
          : response.status === 403
            ? "Bạn không có quyền thực hiện thao tác này"
            : "Không thực hiện được yêu cầu"),
    );
    error.status = response.status;
    throw error;
  }
  return data;
}
export const api = {
  me: () => request("/auth/me"),
  login: async (username, password) => {
    await request("/auth/login", {
      method: "POST",
      form: true,
      body: { username, password },
    });
    csrf = null;
    return request("/auth/me");
  },
  logout: async () => {
    await request("/auth/logout", { method: "POST" });
    csrf = null;
  },
  shipments: (page = 0, status = "") =>
    request(
      `/shipments?page=${page}&size=10${status ? "&status=" + encodeURIComponent(status) : ""}`,
    ),
  shipment: (id) => request(`/shipments/${id}`),
  createShipment: (body) => request("/shipments", { method: "POST", body }),
  command: (id, action, body = {}) =>
    request(`/shipments/${id}/${action}`, { method: "POST", body }),
  vehicles: () => request("/vehicles"),
  saveVehicle: (body, id) =>
    request("/vehicles" + (id ? `/${id}` : ""), {
      method: id ? "PUT" : "POST",
      body,
    }),
  drivers: () => request("/shipments/drivers"),
  accounts: (role) => request("/accounts?role=" + encodeURIComponent(role)),
  createAccount: (body) => request("/accounts", { method: "POST", body }),
  carbon: (id) => request(`/shipments/${id}/carbon`),
  fuel: (id) => request(`/shipments/${id}/fuel`),
  submitFuel: (id, body) =>
    request(`/shipments/${id}/fuel`, { method: "POST", body }),
  reviewFuel: (id, body) =>
    request(`/fuel/${id}/review`, { method: "POST", body }),
  report: () => request("/reports/co2"),
};
