package com.euphoria.client.screen;

/**
 * Маркер наших экранов. Нужен, чтобы {@link ScreenReplacer} не подменял
 * уже подменённые экраны и не уходил в бесконечную рекурсию.
 */
public interface EuphoriaScreenMarker {
}
