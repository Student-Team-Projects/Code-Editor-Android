package com.example.codeeditor.e2e

/**
    Marks the tests of the quick run before every PR. Run only these with
    `-Pandroid.testInstrumentationRunnerArguments.annotation=com.example.codeeditor.e2e.Smoke`.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
annotation class Smoke
