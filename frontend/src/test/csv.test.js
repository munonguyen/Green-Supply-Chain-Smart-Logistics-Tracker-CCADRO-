import { it, expect } from "vitest";
import { csvCell, reportCsv } from "../csv";
it("exports addresses safely when opened in a spreadsheet", () => {
  expect(csvCell('=HYPERLINK("x")')).toBe('"\'=HYPERLINK(""x"")"');
  expect(csvCell('Cảng, kho "A"')).toBe('"Cảng, kho ""A"""');
});
it("keeps units and source in the CSV report", () => {
  const csv = reportCsv([
    {
      shipmentId: 1,
      customerName: "Test",
      origin: "A",
      destination: "B",
      plateNumber: "T-1",
      consumedLiters: 100,
      co2Kg: 269.72,
      revision: 1,
      factorKgPerLiter: 2.6972,
      factorVersion: "TEST",
      factorSource: "https://example.com/test",
    },
  ]);
  expect(csv).toContain("CO2 TTW tham khảo (kg)");
  expect(csv).toContain("https://example.com/test");
  expect(csv).not.toContain("CO2e");
});
