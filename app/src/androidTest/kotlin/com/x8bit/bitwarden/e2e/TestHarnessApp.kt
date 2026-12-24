package com.x8bit.bitwarden.e2e

/**
 * Package of the `:testharness` debug build that cross-app tests drive.
 */
const val HARNESS_PACKAGE: String = "com.bitwarden.testharness.dev"

/**
 * The harness's launcher activity.
 */
const val HARNESS_ACTIVITY: String = "$HARNESS_PACKAGE/com.bitwarden.testharness.MainActivity"

/**
 * Secure setting that holds the device's autofill service.
 */
const val AUTOFILL_SETTING: String = "autofill_service"
