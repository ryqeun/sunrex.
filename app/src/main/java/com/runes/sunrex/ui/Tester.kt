package com.runes.sunrex.ui

/** Arms and calls off a test alarm; both live in the view model. */
class Tester(val start: (inMs: Long) -> Unit, val cancel: () -> Unit)
