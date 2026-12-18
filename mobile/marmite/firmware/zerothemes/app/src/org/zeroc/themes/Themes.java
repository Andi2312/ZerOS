package org.zeroc.themes;

/**
 * Реестр тем и скрипты для них.
 *
 * Тема — это набор RRO-оверлеев (включаются/выключаются через `cmd overlay`)
 * плюс persist-свойство для того, что оверлеем не сделать: в польской теме
 * SystemUI красит выключенные плитки быстрых настроек в белый по
 * persist.zeroc.polish=1.
 *
 * Оверлеи лежат в /system/product/overlay как runtime-RRO (isStatic=false),
 * поэтому по умолчанию они выключены и система выглядит как сток.
 */
final class Themes {

    /** Оверлеи польской темы: фреймворк (акцент, фоны), SystemUI (шторка) и
     *  «Настройки» (у них свои цвета фона). */
    static final String[] POLISH_OVERLAYS = {
            "org.zeroc.theme.polish",
            "org.zeroc.theme.polish.systemui",
            "org.zeroc.theme.polish.settings",
    };

    /** Свойство, по которому SystemUI рисует белые плитки быстрых настроек. */
    static final String POLISH_PROP = "persist.zeroc.polish";

    static final String DEFAULT_ID = "default";
    static final String POLISH_ID = "polish";

    static final Theme[] ALL = {
            new Theme(DEFAULT_ID, R.string.theme_default_title,
                    R.string.theme_default_summary, false),
            new Theme(POLISH_ID, R.string.theme_polish_title,
                    R.string.theme_polish_summary, true),
    };

    private Themes() { }

    static Theme byId(String id) {
        for (Theme t : ALL) {
            if (t.id.equals(id)) { return t; }
        }
        return null;
    }

    /**
     * Состояние по значению persist-свойства: приложение ставит его вместе с
     * оверлеями, поэтому читать его можно без root.
     */
    static String stateFromProp(String value) {
        return "1".equals(value == null ? "" : value.trim()) ? POLISH_ID : DEFAULT_ID;
    }

    /**
     * Скрипт применения темы (запускается через su). Кроме включения оверлеев
     * и свойства он в конце проверяет результат по `cmd overlay list` и
     * печатает `@@check <пакет> <1|0|-1>`: -1 — оверлея нет в системе.
     */
    static String applyScript(Theme theme) {
        StringBuilder sb = new StringBuilder();
        String packages = "";
        for (String p : POLISH_OVERLAYS) { packages += p + " "; }
        packages = packages.trim();

        sb.append("PKGS=\"").append(packages).append("\"\n");
        sb.append("for p in $PKGS; do\n");
        sb.append("  out=$(cmd overlay ")
                .append(theme.polish ? "enable" : "disable")
                .append(" --user 0 \"$p\" 2>&1); rc=$?\n");
        sb.append("  echo \"@@ovl $p rc=$rc $out\"\n");
        sb.append("done\n");
        sb.append("setprop ").append(POLISH_PROP).append(' ')
                .append(theme.polish ? "1" : "0").append('\n');
        sb.append("echo \"@@prop ").append(POLISH_PROP).append("=$(getprop ")
                .append(POLISH_PROP).append(")\"\n");
        sb.append("list=$(cmd overlay list)\n");
        sb.append("for p in $PKGS; do\n");
        sb.append("  if printf '%s\\n' \"$list\" | grep -qxF \"[x] $p\"; then echo \"@@check $p 1\"\n");
        sb.append("  elif printf '%s\\n' \"$list\" | grep -qxF \"[ ] $p\"; then echo \"@@check $p 0\"\n");
        sb.append("  else echo \"@@check $p -1\"; fi\n");
        sb.append("done\n");
        return sb.toString();
    }

    /**
     * Проверка результата по маркерам `@@check`: true — все оверлеи в нужном
     * состоянии, null — оверлея нет в системе, false — включить не вышло.
     */
    static Boolean verify(String themeId, String output) {
        Theme theme = byId(themeId);
        int expected = theme != null && theme.polish ? 1 : 0;
        int seen = 0;
        for (String line : output.split("\n")) {
            String s = line.trim();
            if (!s.startsWith("@@check ")) { continue; }
            String[] parts = s.split(" ");
            if (parts.length < 3) { continue; }
            seen++;
            if (parts[2].equals("-1")) { return null; }
            if (!parts[2].equals(String.valueOf(expected))) { return Boolean.FALSE; }
        }
        return seen == POLISH_OVERLAYS.length ? Boolean.TRUE : Boolean.FALSE;
    }
}
