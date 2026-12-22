package io.github.composefluent.window

/** Window decoration APIs may change or be removed in future releases. */
@RequiresOptIn(message = "This window decoration API is experimental and may change or be removed.")
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY)
annotation class ExperimentalWindowApi
