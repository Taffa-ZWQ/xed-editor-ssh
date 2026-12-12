package com.rk.ssh

import java.util.UUID

/** How a connection authenticates against the remote host. */
enum class SshAuthType {
    PASSWORD,
    PRIVATE_KEY,
}

/**
 * A saved SSH connection.
 *
 * Instances are persisted as JSON (see [SshConnectionStore]), so every field must stay Gson friendly.
 */
data class SshConnection(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val host: String = "",
    val port: Int = 22,
    val username: String = "",
    val authType: SshAuthType = SshAuthType.PASSWORD,
    val password: String = "",
    val privateKey: String = "",
    val passphrase: String = "",
    val remotePath: String = "/",
) {
    /** Display name used in lists and as the workspace tab title. */
    val label: String
        get() = name.ifBlank { "$username@$host" }

    val target: String
        get() = "$username@$host:$port"
}
