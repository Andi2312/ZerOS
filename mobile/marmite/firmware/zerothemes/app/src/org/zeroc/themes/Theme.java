package org.zeroc.themes;

/**
 * Список тем ZerOS и sh-скрипты их применения.
 *
 * Тема — это набор RRO-оверлеев (включаются/выключаются через `cmd overlay`)
 * плюс persist-свойство для того, что оверлеем не сделать: в польской теме
 * SystemUI красит выключенные плитки быстрых настроек в белый по
 * persist.zeroc.polish=1.
 */
final class Theme {

    final String id;
    final int titleRes;
    final int summaryRes;
    /** true — включает польские оверлеи и свойство плиток. */
    final boolean polish;

    Theme(String id, int titleRes, int summaryRes, boolean polish) {
        this.id = id;
        this.titleRes = titleRes;
        this.summaryRes = summaryRes;
        this.polish = polish;
    }
}
