package ru.ivanivorontsov.pocoguard.core

enum class OverlayAction { SHOW, HIDE, KEEP }

object OverlayPolicy {
    /**
     * @param fg пакет активного окна (null — неизвестно)
     * @param hiddenForAllowed чёрный экран сейчас скрыт, потому что пользователь в разрешённом приложении
     * @param neutral окна, которые не меняют состояние (клавиатура, шторка, сам страж)
     */
    fun decide(
        locked: Boolean,
        fg: String?,
        hiddenForAllowed: Boolean,
        allowed: Set<String>,
        alwaysAllowed: Set<String>,
        neutral: Set<String>,
    ): OverlayAction {
        if (!locked) return OverlayAction.HIDE
        if (fg == null) return OverlayAction.SHOW
        if (fg in allowed || fg in alwaysAllowed) return OverlayAction.HIDE
        if (fg in neutral) return if (hiddenForAllowed) OverlayAction.KEEP else OverlayAction.SHOW
        return OverlayAction.SHOW
    }

    /** Разрешёнными могут быть только установленные приложения, кроме лаунчеров, настроек и самого стража. */
    fun effectiveAllowed(selected: Set<String>, installed: Set<String>, excluded: Set<String>): Set<String> =
        selected.filter { it in installed && it !in excluded }.toSet()

    fun selectable(installed: Collection<String>, excluded: Set<String>): List<String> =
        installed.filter { it !in excluded }.distinct()
}
