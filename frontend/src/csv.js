// Quote CSV cells and neutralize spreadsheet formulas from user-entered addresses/names.
export function csvCell(value) {
  let text = String(value ?? "");
  if (/^[=+\-@\t\r]/.test(text)) text = "'" + text;
  return '"' + text.replace(/"/g, '""') + '"';
}
export function reportCsv(rows) {
  const headers = [
    "Mã đơn",
    "Khách hàng",
    "Nơi nhận",
    "Nơi giao",
    "Biển số",
    "Lít tiêu thụ",
    "CO2 TTW tham khảo (kg)",
    "Phiên bản",
    "Hệ số kg CO2/L",
    "Phiên bản hệ số",
    "Nguồn",
  ];
  const fields = [
    "shipmentId",
    "customerName",
    "origin",
    "destination",
    "plateNumber",
    "consumedLiters",
    "co2Kg",
    "revision",
    "factorKgPerLiter",
    "factorVersion",
    "factorSource",
  ];
  return (
    "\uFEFF" +
    [
      headers.map(csvCell).join(","),
      ...rows.map((row) => fields.map((key) => csvCell(row[key])).join(",")),
    ].join("\r\n")
  );
}
