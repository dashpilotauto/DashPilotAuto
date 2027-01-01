package com.dashpilotauto.app.engine;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Exact bilingual semantics for accessibility labels. Never match a substring of a message. */
public final class DoorDashLabels {
    private DoorDashLabels() {}
    private static final Pattern MARKS=Pattern.compile("[\\p{M}\\u200B-\\u200F\\u2060\\uFEFF]+");
    private static final Pattern GAP=Pattern.compile("[\\s\\p{Z}]+");
    private static final Pattern ROLE=Pattern.compile("^(?:boton|button)[,: ]+|[, ]+(?:boton|button)$");
    private static final Pattern YES=Pattern.compile("(?:aceptar(?: (?:la )?oferta)?|accept(?: offer)?)(?:[ ,·:]+(?:[0-9]{1,2}:[0-5][0-9]|[0-9]{1,2} ?(?:s|sec|seg|segundos|seconds)|\\([0-9]{1,2}\\)))?");
    private static final Pattern NO=Pattern.compile("(?:decline|rechazar)(?:[ ,·:]+(?:[0-9]{1,2}:[0-5][0-9]|[0-9]{1,2} ?s))?");
    private static final Pattern STOP=Pattern.compile("(?:^|[^a-z])(?:call|calling|dial|phone|llamar|llamada|telefono|foto|fotos|photo|photos|attachment|adjuntar|camera|camara|gallery|galeria|support|help|soporte|ayuda|video|audio|voice|voz|microfono|microphone|receipt|recibo|payment|pago|emergency|emergencia)(?:$|[^a-z])");
    private static final Pattern CUSTOMER=Pattern.compile("^(?:tu cliente|your customer)[:, ]+([\\p{L}][\\p{L} .'-]{1,59})$");
    public static String clean(String value) {
        if (value==null || value.isEmpty()) return "";
        String n=MARKS.matcher(Normalizer.normalize(value,Normalizer.Form.NFD)).replaceAll("");
        n=GAP.matcher(n).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
        return ROLE.matcher(n).replaceAll("").trim();
    }
    public static boolean accept(String s) { return s!=null && s.length()<=96 && YES.matcher(clean(s)).matches(); }
    public static boolean decline(String s) { return s!=null && s.length()<=96 && NO.matcher(clean(s)).matches(); }
    public static boolean unrelated(String s) { return STOP.matcher(clean(s)).find(); }
    public static String customerHeader(String s) {
        if(s==null || s.length()>100) return "";
        java.util.regex.Matcher m=CUSTOMER.matcher(clean(s));
        return m.matches() ? m.group(1).trim() : "";
    }
    public static boolean compatible(boolean accept, boolean decline, boolean directions, boolean entry, boolean send) {
        return (accept?1:0)+(decline?1:0)+(directions?1:0)+(entry?1:0)+(send?1:0)<=1;
    }
    public static boolean windowAllowed(int expected, int current, boolean driver, boolean activeApp, boolean locked) {
        return expected>=0 && expected==current && driver && activeApp && !locked;
    }
}
