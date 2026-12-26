from pathlib import Path

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"

# 1. Hacer scrollable opcional en StripePaywallScreen.kt para que funcione dentro de LazyColumn sin crash
paywall_path = base / "billing/StripePaywallScreen.kt"
s_pw = paywall_path.read_text(encoding="utf-8")

if "scrollable: Boolean = true" not in s_pw:
    s_pw = s_pw.replace(
        "fun StripePaywallScreen() {",
        "fun StripePaywallScreen(scrollable: Boolean = true) {",
        1
    )
    s_pw = s_pw.replace(
        ".verticalScroll(rememberScrollState())",
        ".let { if (scrollable) it.verticalScroll(rememberScrollState()) else it }",
        1
    )
    paywall_path.write_text(s_pw, encoding="utf-8")
    print("✅ StripePaywallScreen.kt actualizado con soporte para LazyColumn (scrollable = false).")

# 2. Agregar ProPage.PAGOS y su rama en DashPilotScreen.kt
screen_path = base / "ui/DashPilotScreen.kt"
s_sc = screen_path.read_text(encoding="utf-8")

# 2a. Agregar entrada PAGOS en enum class ProPage (visible en el área Ajustes)
if "PAGOS(ProArea." not in s_sc:
    anchor_enum = 'FILTERS(ProArea.OFFERS, "Filtros y AR", "Rentabilidad, aceptación y reglas inteligentes", Icons.Rounded.Tune),'
    if anchor_enum in s_sc:
        pagos_pro_page = (
            '\n    PAGOS(ProArea.SETTINGS, "Pagos PRO", "Licencia, planes Stripe y 3 días gratis", Icons.Rounded.Star),'
        )
        s_sc = s_sc.replace(anchor_enum, anchor_enum + pagos_pro_page, 1)
        print("✅ ProPage.PAGOS agregado al menú (Ajustes -> Pagos PRO).")
    else:
        print("⚠️ No se encontró la línea exacta de FILTERS en ProPage.")

# 2b. Conectar ProPage.PAGOS en el when junto a ProPage.BUBBLE
if "ProPage.PAGOS ->" not in s_sc:
    anchor_when = "ProPage.BUBBLE -> item { BubbleTabSection(theme) }"
    if anchor_when in s_sc:
        s_sc = s_sc.replace(
            anchor_when,
            anchor_when + "\n                            ProPage.PAGOS -> item { com.dashpilotauto.app.billing.StripePaywallScreen(scrollable = false) }",
            1
        )
        print("✅ Rama ProPage.PAGOS conectada a StripePaywallScreen(scrollable = false).")
    else:
        print("⚠️ No se encontró la línea exacta de ProPage.BUBBLE en el when.")

screen_path.write_text(s_sc, encoding="utf-8")
