import { ImageResponse } from "next/og";

export const alt = "LibManager — Private Self-Study Library & Reading Room Management SaaS India";
export const size = { width: 1200, height: 630 };
export const contentType = "image/png";

export default function OpenGraphImage() {
  return new ImageResponse(
    (
      <div
        style={{
          height: "100%",
          width: "100%",
          display: "flex",
          flexDirection: "column",
          justifyContent: "space-between",
          backgroundColor: "#0f172a",
          color: "#ffffff",
          padding: "56px 64px",
        }}
      >
        <div style={{ display: "flex", alignItems: "center", gap: "16px" }}>
          <div
            style={{
              width: "52px",
              height: "52px",
              borderRadius: "14px",
              backgroundColor: "#2563eb",
              display: "flex",
              alignItems: "center",
              justifyContent: "center",
              fontSize: "26px",
              fontWeight: 800,
            }}
          >
            LM
          </div>
          <div style={{ fontSize: "28px", fontWeight: 700, color: "#93c5fd" }}>LibManager</div>
        </div>

        <div style={{ display: "flex", flexDirection: "column", gap: "18px", maxWidth: "980px" }}>
          <div style={{ fontSize: "54px", fontWeight: 800, lineHeight: 1.15 }}>
            Self-Study Library &amp; Reading Room SaaS for India
          </div>
          <div style={{ fontSize: "26px", color: "#cbd5e1", lineHeight: 1.4 }}>
            Clash-Free Shift Seat Mapping · Floating Hours · QR Onboarding · Automated WhatsApp PDF
            Receipts · 9 Indian Languages
          </div>
        </div>

        <div
          style={{
            display: "flex",
            justifyContent: "space-between",
            alignItems: "center",
            borderTop: "1px solid #334155",
            paddingTop: "24px",
            fontSize: "22px",
            color: "#34d399",
            fontWeight: 700,
          }}
        >
          <span>Starting at INR 59/month · 30-Day Free Pro Trial</span>
          <span style={{ color: "#94a3b8", fontWeight: 500 }}>DPDP Act 2023 Compliant</span>
        </div>
      </div>
    ),
    { ...size }
  );
}
