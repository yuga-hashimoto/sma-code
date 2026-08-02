package com.yugahashimoto.andcode.core

/**
 * User-visible product identity for the independently maintained SmaCode repository.
 *
 * Compatibility-sensitive Android identifiers intentionally remain under the inherited
 * `com.yugahashimoto.andcode` namespace until a separately tested migration is approved.
 */
object ProductIdentity {
    const val DISPLAY_NAME = "SmaCode"
    const val GITHUB_OWNER = "yuga-hashimoto"
    const val GITHUB_REPOSITORY_NAME = "sma-code"
    const val GITHUB_SLUG = "$GITHUB_OWNER/$GITHUB_REPOSITORY_NAME"
    const val GITHUB_REPOSITORY = "https://github.com/$GITHUB_SLUG"
}
