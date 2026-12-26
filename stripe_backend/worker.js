/**
 * Cloudflare Worker para DashPilotAuto + Stripe + KV (LICENSES_KV)
 * Variables de entorno necesarias en Cloudflare:
 *  - STRIPE_SECRET_KEY (tu sk_live_... o sk_test_...)
 *  - STRIPE_WEBHOOK_SECRET (tu whsec_...)
 *  - KV Namespace binding: LICENSES_KV
 */
const PRICE_MAP = {
  // Reemplaza cada valor con el price_... creado en tu panel de Stripe
  basic_hourly:  { amountCents: 149,  name: "DashPilotAuto Básico - 1 Hora" },
  basic_daily:   { amountCents: 399,  name: "DashPilotAuto Básico - 1 Día" },
  basic_weekly:  { amountCents: 1299, name: "DashPilotAuto Básico - Semanal" },
  basic_monthly: { amountCents: 2999, name: "DashPilotAuto Básico - Mensual" },
  basic_annual:  { amountCents: 24999, name: "DashPilotAuto Básico - Anual" },
  pro_hourly:    { amountCents: 249,  name: "DashPilotAuto PRO - 1 Hora" },
  pro_daily:     { amountCents: 599,  name: "DashPilotAuto PRO - 1 Día" },
  pro_weekly:    { amountCents: 1999, name: "DashPilotAuto PRO - Semanal" },
  pro_monthly:   { amountCents: 4999, name: "DashPilotAuto PRO - Mensual" },
  pro_annual:    { amountCents: 39999, name: "DashPilotAuto PRO - Anual" },
  elite_hourly:  { amountCents: 349,  name: "DashPilotAuto Élite - 1 Hora" },
  elite_daily:   { amountCents: 799,  name: "DashPilotAuto Élite - 1 Día" },
  elite_weekly:  { amountCents: 2499, name: "DashPilotAuto Élite - Semanal" },
  elite_monthly: { amountCents: 6499, name: "DashPilotAuto Élite - Mensual" },
  elite_annual:  { amountCents: 49999, name: "DashPilotAuto Élite - Anual" }
};

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const json = (data, status = 200) =>
      new Response(JSON.stringify(data), { status, headers: { "Content-Type": "application/json" } });

    // 1. Consultar estado de licencia por deviceId (sirve también para restaurar al reinstalar)
    if (request.method === "GET" && url.pathname === "/license-status") {
      const deviceId = url.searchParams.get("deviceId");
      if (!deviceId) return json({ error: "Falta deviceId" }, 400);
      const record = await env.LICENSES_KV.get(`dev:${deviceId}`, { type: "json" });
      if (!record) {
        return json({ active: false, tier: "none", expiresAtMs: 0, trialUsed: false, isTrial: false });
      }
      const active = record.expiresAtMs > Date.now();
      return json({
        active,
        tier: active ? record.tier : "none",
        expiresAtMs: record.expiresAtMs,
        trialUsed: !!record.trialUsed,
        isTrial: !!record.isTrial
      });
    }

    // 2. Activar 3 días gratis (estrictamente 1 sola vez por deviceId)
    if (request.method === "POST" && url.pathname === "/start-trial") {
      const { deviceId } = await request.json();
      if (!deviceId) return json({ error: "Falta deviceId" }, 400);
      const existing = await env.LICENSES_KV.get(`dev:${deviceId}`, { type: "json" });
      if (existing && existing.trialUsed) {
        return json({ error: "Los 3 días gratis ya fueron usados en este dispositivo.", trialUsed: true }, 403);
      }
      const expiresAtMs = Date.now() + 72 * 60 * 60 * 1000;
      const updated = { tier: "pro", expiresAtMs, trialUsed: true, isTrial: true };
      await env.LICENSES_KV.put(`dev:${deviceId}`, JSON.stringify(updated));
      return json({ active: true, ...updated });
    }

    // 3. Crear sesión de pago en Stripe Checkout
    if (request.method === "POST" && url.pathname === "/create-checkout") {
      const { deviceId, planId, tier, durationHours } = await request.json();
      const item = PRICE_MAP[planId];
      if (!deviceId || !item) return json({ error: "Plan o deviceId inválido" }, 400);

      const form = new URLSearchParams();
      form.append("mode", "payment");
      form.append("success_url", "https://dashpilotauto.com/pago-exitoso");
      form.append("cancel_url", "https://dashpilotauto.com/pago-cancelado");
      form.append("line_items[0][price_data][currency]", "usd");
      form.append("line_items[0][price_data][unit_amount]", String(item.amountCents));
      form.append("line_items[0][price_data][product_data][name]", item.name);
      form.append("line_items[0][quantity]", "1");
      form.append("metadata[deviceId]", deviceId);
      form.append("metadata[tier]", tier || "pro");
      form.append("metadata[durationHours]", String(durationHours || 24));

      const resp = await fetch("https://api.stripe.com/v1/checkout/sessions", {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${env.STRIPE_SECRET_KEY}`,
          "Content-Type": "application/x-www-form-urlencoded"
        },
        body: form.toString()
      });
      const session = await resp.json();
      if (!resp.ok) return json({ error: session.error?.message || "Error Stripe" }, 500);
      return json({ checkoutUrl: session.url });
    }

    // 4. Webhook oficial de Stripe (activa la licencia al instante cuando se confirma el pago)
    if (request.method === "POST" && url.pathname === "/stripe-webhook") {
      const event = await request.json();
      if (event.type === "checkout.session.completed") {
        const s = event.data.object;
        const deviceId = s.metadata?.deviceId;
        const tier = s.metadata?.tier || "pro";
        const hours = Number(s.metadata?.durationHours || 24);
        if (deviceId) {
          const prev = (await env.LICENSES_KV.get(`dev:${deviceId}`, { type: "json" })) || {};
          const baseTime = Math.max(Date.now(), prev.expiresAtMs || 0);
          const expiresAtMs = baseTime + hours * 60 * 60 * 1000;
          await env.LICENSES_KV.put(`dev:${deviceId}`, JSON.stringify({
            tier,
            expiresAtMs,
            trialUsed: true,
            isTrial: false,
            lastPaymentId: s.id
          }));
        }
      }
      return json({ received: true });
    }

    return json({ ok: true, service: "DashPilotAuto Billing API" });
  }
};
