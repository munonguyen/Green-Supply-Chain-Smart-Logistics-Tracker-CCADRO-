import React from "react";
import { beforeEach, it, expect, vi } from "vitest";
import { render, screen, fireEvent, waitFor } from "@testing-library/react";
import LoginPage from "../pages/LoginPage";
import FuelForm from "../components/FuelForm";
import CarbonSummary from "../components/CarbonSummary";
import ShipmentDetail from "../pages/ShipmentDetail";
import App from "../App";
import { api } from "../api";
vi.mock("../api", () => ({
  api: {
    carbon: vi.fn(),
    me: vi.fn(),
    login: vi.fn(),
    shipments: vi.fn(),
    shipment: vi.fn(),
    fuel: vi.fn(),
    command: vi.fn(),
    submitFuel: vi.fn(),
  },
}));
beforeEach(() => {
  vi.resetAllMocks();
  api.carbon.mockResolvedValue({ status: "MISSING", co2Kg: null });
});
it("logs in using the supplied credentials and server identity", async () => {
  const user = { id: 1, role: "CUSTOMER", displayName: "Test customer" };
  api.login.mockResolvedValue(user);
  const onLogin = vi.fn();
  render(<LoginPage onLogin={onLogin} />);
  fireEvent.change(screen.getByLabelText("Tên đăng nhập"), {
    target: { value: "customer" },
  });
  fireEvent.change(screen.getByLabelText("Mật khẩu"), {
    target: { value: "TestOnly-Password123" },
  });
  fireEvent.click(screen.getByRole("button", { name: "Đăng nhập" }));
  await waitFor(() => expect(onLogin).toHaveBeenCalledWith(user));
  expect(api.login).toHaveBeenCalledWith("customer", "TestOnly-Password123");
});
it("requires all tank quantities and full-cycle confirmation before submitting fuel", async () => {
  api.submitFuel.mockResolvedValue({ id: 1, status: "SUBMITTED" });
  const saved = vi.fn();
  render(<FuelForm shipmentId={7} onSaved={saved} onError={vi.fn()} />);
  fireEvent.click(screen.getByText("Khai báo nhiên liệu / gửi bản điều chỉnh"));
  expect(screen.getByText("Tiêu thụ: Cần đủ bốn giá trị")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Gửi để duyệt" })).toBeDisabled();
  [
    ["Tồn đầu (lít)", "200"],
    ["Nạp vào (lít)", "50"],
    ["Tồn cuối (lít)", "140"],
    ["Tháo / chuyển ra (lít)", "10"],
  ].forEach(([label, value]) =>
    fireEvent.change(screen.getByLabelText(label), { target: { value } }),
  );
  expect(screen.getByText("Tiêu thụ: 100 lít")).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText("Căn cứ đối chiếu"), {
    target: { value: "Synthetic tank balance records" },
  });
  fireEvent.click(screen.getByRole("checkbox"));
  fireEvent.click(screen.getByRole("button", { name: "Gửi để duyệt" }));
  await waitFor(() => expect(saved).toHaveBeenCalled());
  expect(api.submitFuel).toHaveBeenCalledWith(7, {
    openingLiters: 200,
    refilledLiters: 50,
    closingLiters: 140,
    removedLiters: 10,
    evidenceReference: "Synthetic tank balance records",
    wholeTripConfirmed: true,
  });
});
it("does not turn missing carbon into zero or CO2e", () => {
  const { rerender } = render(
    <CarbonSummary carbon={{ status: "MISSING", co2Kg: null }} />,
  );
  expect(screen.getByText("Chưa có kết quả được duyệt")).toBeInTheDocument();
  expect(screen.queryByText("0 kg CO₂")).not.toBeInTheDocument();
  rerender(
    <CarbonSummary
      carbon={{
        status: "APPROVED",
        co2Kg: 269.72,
        factorVersion: "TEST",
        factorSource: "https://example.com/source",
      }}
    />,
  );
  expect(screen.getByText("269,72 kg CO₂")).toBeInTheDocument();
  expect(
    screen.getByText(/Không bao gồm phát thải sản xuất nhiên liệu/),
  ).toBeInTheDocument();
});
it("shows customer orders without operations management controls", async () => {
  api.me.mockResolvedValue({
    id: 1,
    role: "CUSTOMER",
    displayName: "Test customer",
  });
  api.shipments.mockResolvedValue({
    items: [],
    page: 0,
    totalPages: 0,
    totalElements: 0,
  });
  render(<App />);
  expect(
    await screen.findByRole("heading", { name: "Đơn của tôi" }),
  ).toBeInTheDocument();
  expect(
    screen.queryByRole("button", { name: "Đội xe" }),
  ).not.toBeInTheDocument();
  expect(
    screen.queryByRole("button", { name: "Tài khoản" }),
  ).not.toBeInTheDocument();
  expect(screen.queryByText("TRIP-DEMO")).not.toBeInTheDocument();
});
it("shows source failure without invented shipments", async () => {
  api.me.mockResolvedValue({
    id: 1,
    role: "CUSTOMER",
    displayName: "Test customer",
  });
  api.shipments.mockRejectedValue(new Error("MySQL unavailable"));
  render(<App />);
  expect(await screen.findByRole("alert")).toHaveTextContent(
    "MySQL unavailable",
  );
  expect(screen.queryByText("0 đơn phù hợp bộ lọc")).not.toBeInTheDocument();
});
it("keeps delivery separate from finishing the return interval", async () => {
  const delivered = {
    id: 7,
    status: "DELIVERED",
    origin: "Test origin",
    destination: "Test destination",
    cargoWeightTons: 5,
    carbon: { status: "MISSING" },
  };
  api.shipment.mockResolvedValueOnce(delivered).mockResolvedValue({
    ...delivered,
    status: "COMPLETED",
    totalDistanceKm: 120,
    emptyDistanceKm: 20,
  });
  api.command.mockResolvedValue({ status: "COMPLETED" });
  api.fuel.mockResolvedValue([]);
  render(
    <ShipmentDetail
      id={7}
      user={{ role: "DRIVER" }}
      onBack={vi.fn()}
      onError={vi.fn()}
    />,
  );
  expect(
    await screen.findByRole("heading", { name: "Kết thúc toàn bộ chuyến" }),
  ).toBeInTheDocument();
  expect(
    screen.queryByText("Khai báo nhiên liệu / gửi bản điều chỉnh"),
  ).not.toBeInTheDocument();
  fireEvent.change(screen.getByLabelText("Tổng quãng đường (km)"), {
    target: { value: "120" },
  });
  fireEvent.change(screen.getByLabelText("Quãng đường rỗng (km)"), {
    target: { value: "20" },
  });
  fireEvent.click(screen.getByRole("button", { name: "Hoàn tất chu kỳ" }));
  expect(
    await screen.findByText("Khai báo nhiên liệu / gửi bản điều chỉnh"),
  ).toBeInTheDocument();
  expect(api.command).toHaveBeenCalledWith(7, "complete", {
    totalDistanceKm: 120,
    emptyDistanceKm: 20,
  });
});
