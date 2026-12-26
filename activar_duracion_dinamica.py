from pathlib import Path
import re

root = Path.cwd()
billing_dir = root / "app/src/main/java/com/dashpilotauto/app/billing"
backend_dir = root / "stripe_backend"

# 1. Actualizar stripe_backend/worker.js con durationHours y label editables
(backend_dir / "worker.js").write_text('''/**
 * Cloudflare Worker para DashPilotAuto + Stripe + KV (LICENSES_KV)
 * Edita amountCents (centavos sin cero a la izquierda), durationHours (horas) y label (texto en la app).
 */
const PRICE_MAP = {
  // BÁSICO
  basic_hourly:  { tier: "basic", duration: "hourly",  durationHours: 1,    label: "Por Hora", amountCents: 99,   badge: "",            name: "DashPilotAuto Básico - 1 Hora" },
  basic_daily:   { tier: "basic", duration: "daily",   durationHours: 24,   label: "Por Día",  amountCents: 199,  badge: "",            name: "DashPilotAuto Básico - 1 Día" },
  basic_weekly:  { tier: "basic", duration: "weekly",  durationHours: 168,  label: "Semanal",  amountCents: 299,  badge: "",            name: "DashPilotAuto Básico - Semanal" },
  basic_monthly: { tier: "basic", duration: "monthly", durationHours: 720,  label: "Mensual",  amountCents: 399,  badge: "Popular",     name: "DashPilotAuto Básico - Mensual" },
  basic_annual:  { tier: "basic", duration: "annual",  durationHours: 8760, label: "Anual",    amountCents: 499,  badge: "Ahorra 30%",  name: "DashPilotAuto Básico - Anual" },

  // PRO AUTOCLICK
  pro_hourly:    { tier: "pro",   duration: "hourly",  durationHours: 1,    label: "Por Hora", amountCents: 149,  badge: "",            name: "DashPilotAuto PRO - 1 Hora" },
  pro_daily:     { tier: "pro",   duration: "daily",   durationHours: 24,   label: "Por Día",  amountCents: 249,  badge: "",            name: "DashPilotAuto PRO - 1 Día" },
  pro_weekly:    { tier: "pro",   duration: "weekly",  durationHours: 168,  label: "Semanal",  amountCents: 349,  badge: "",            name: "DashPilotAuto PRO - Semanal" },
  pro_monthly:   { tier: "pro",   duration: "monthly", durationHours: 720,  label: "Mensual",  amountCents: 449,  badge: "Más vendido", name: "DashPilotAuto PRO - Mensual" },
  pro_annual:    { tier: "pro",   duration: "annual",  durationHours: 8760, label: "Anual",    amountCents: 549,  badge: "Ahorra 33%",  name: "DashPilotAuto PRO - Anual" },

  // ÉLITE TOTAL
  elite_hourly:  { tier: "elite", duration: "hourly",  durationHours: 1,    label: "Por Hora", amountCents: 299,  badge: "",            name: "DashPilotAuto Élite - 1 Hora" },
  elite_daily:   { tier: "elite", duration: "daily",   durationHours: 24,   label: "Por Día",  amountCents: 399,  badge: "",            name: "DashPilotAuto Élite - 1 Día" },
  elite_weekly:  { tier: "elite", duration: "weekly",  durationHours: 168,  label: "Semanal",  amountCents: 499,  badge: "",            name: "DashPilotAuto Élite - Semanal" },
  elite_monthly: { tier: "elite", duration: "monthly", durationHours: 720,  label: "Mensual",  amountCents: 599,  badge: "Full",        name: "DashPilotAuto Élite - Mensual" },
  elite_annual:  { tier: "elite", duration: "annual",  durationHours: 8760, label: "Anual",    amountCents: 1099, badge: "Mejor valor", name: "DashPilotAuto Élite - Anual" }
};

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const json = (data, status = 200) =>
      new Response(JSON.stringify(data), { status, headers: { "Content-Type": "application/json" } });

    // 0. Catálogo dinámico de precios y duraciones para la app Android
    if (request.method === "GET" && url.pathname === "/plans") {
      const plans = Object.entries(PRICE_MAP).map(([planId, item]) => ({
        planId,
        tier: item.tier,
        duration: item.duration,
        durationHours: item.durationHours,
        label: item.label || "",
        amountCents: item.amountCents,
        priceUsd: `$${(item.amountCents / 100).toFixed(2)}`,
        badge: item.badge || ""
      }));
      return json({ plans });
    }

    // 1. Consultar estado de licencia por deviceId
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

    // 2. Activar 3 días gratis (1 sola vez por deviceId)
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

    // 3. Crear sesión de pago en Stripe Checkout (usa las horas reales del servidor)
    if (request.method === "POST" && url.pathname === "/create-checkout") {
      const { deviceId, planId, tier, durationHours } = await request.json();
      const item = PRICE_MAP[planId];
      if (!deviceId || !item) return json({ error: "Plan o deviceId inválido" }, 400);

      const finalHours = item.durationHours || durationHours || 24;
      const form = new URLSearchParams();
      form.append("mode", "payment");
      form.append("success_url", "https://dashpilotauto.com/pago-exitoso");
      form.append("cancel_url", "https://dashpilotauto.com/pago-cancelado");
      form.append("line_items[0][price_data][currency]", "usd");
      form.append("line_items[0][price_data][unit_amount]", String(item.amountCents));
      form.append("line_items[0][price_data][product_data][name]", item.name);
      form.append("line_items[0][quantity]", "1");
      form.append("metadata[deviceId]", deviceId);
      form.append("metadata[tier]", item.tier || tier || "pro");
      form.append("metadata[durationHours]", String(finalHours));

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

    // 4. Webhook oficial de Stripe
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
''', encoding="utf-8")
print("✅ stripe_backend/worker.js actualizado con durationHours y label.")

# 2. Agregar customLabel y customDurationHours a BillingPlanOption en LicenseModels.kt
models_path = billing_dir / "LicenseModels.kt"
s_mod = models_path.read_text(encoding="utf-8")

if "customDurationHours" not in s_mod:
    s_mod = re.sub(
        r'data class BillingPlanOption\s*\(([^)]+)\)',
        lambda m: (
            f'data class BillingPlanOption({m.group(1).rstrip()},\n'
            f'    val customLabel: String = "",\n'
            f'    val customDurationHours: Int = 0\n'
            f') {{\n'
            f'    val displayLabel: String get() = customLabel.ifBlank {{ duration.label }}\n'
            f'    val effectiveHours: Int get() = if (customDurationHours > 0) customDurationHours else duration.hours\n'
            f'}}'
        ),
        s_mod,
        count=1
    )
    models_path.write_text(s_mod, encoding="utf-8")
    print("✅ LicenseModels.kt actualizado con displayLabel y effectiveHours.")

# 3. Leer label y durationHours en LicenseManager.kt
lm_path = billing_dir / "LicenseManager.kt"
s_lm = lm_path.read_text(encoding="utf-8")

if 'o.optInt("durationHours"' not in s_lm:
    s_lm = s_lm.replace(
        'val badge = o.optString("badge", "")\n'
        '                    if (planId.isNotBlank() && priceUsd.isNotBlank() && tier != LicenseTier.NONE) {\n'
        '                        loaded.add(BillingPlanOption(planId, tier, dur, priceUsd, badge))\n'
        '                    }',
        'val badge = o.optString("badge", "")\n'
        '                    val customLabel = o.optString("label", "")\n'
        '                    val customHours = o.optInt("durationHours", 0)\n'
        '                    if (planId.isNotBlank() && priceUsd.isNotBlank() && tier != LicenseTier.NONE) {\n'
        '                        loaded.add(BillingPlanOption(planId, tier, dur, priceUsd, badge, customLabel, customHours))\n'
        '                    }',
        1
    )
    s_lm = s_lm.replace("plan.duration.hours", "plan.effectiveHours")
    lm_path.write_text(s_lm, encoding="utf-8")
    print("✅ LicenseManager.kt actualizado para leer label y durationHours.")

# 4. Mostrar plan.displayLabel en StripePaywallScreen.kt
pw_path = billing_dir / "StripePaywallScreen.kt"
s_pw = pw_path.read_text(encoding="utf-8")

if "plan.duration.label" in s_pw:
    s_pw = s_pw.replace("plan.duration.label", "plan.displayLabel")
    pw_path.write_text(s_pw, encoding="utf-8")
    print("✅ StripePaywallScreen.kt actualizado para mostrar el nombre dinámico del plan.")
