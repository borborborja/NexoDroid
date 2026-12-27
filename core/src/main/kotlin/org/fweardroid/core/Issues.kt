package org.fweardroid.core

import java.io.EOFException
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

/** Stable wire errors. Localization happens on the device displaying the result. */
enum class Issue {
    CONNECTION, TIMEOUT, CERTIFICATE, PROTOCOL, NEW_QR, WRONG_CODE, DECLINED, CLAIMED, LIMIT, BUSY,
    BAD_ADDRESS, BAD_REPO, REPO_CONFLICT, DUPLICATE, BAD_PIN, SIGNATURE, INDEX, OLD_INDEX, HASH,
    TOO_LARGE, NO_SPACE, INVALID_APK, WRONG_DEVICE, DOWNGRADE, INCOMPATIBLE, WRONG_VARIANT, INSTALL_FAILED, PERMISSION,
    ADB_PAIR, ADB_CONNECT, ADB_INSTALL, NO_INSTALLER, NO_CAMERA, CANCELLED, GENERIC
}

fun Throwable.issue(default: Issue = Issue.GENERIC): Issue {
    Issue.entries.firstOrNull { it.name == message }?.let { return it }
    return when (this) {
        is SocketTimeoutException -> Issue.TIMEOUT
        // Android wraps a lost TCP connection during the handshake in SSLHandshakeException.
        // Receiving no certificate is different from rejecting a presented identity.
        is SSLException -> when (cause) {
            is EOFException, is SocketException -> Issue.CONNECTION
            is SocketTimeoutException -> Issue.TIMEOUT
            else -> Issue.CERTIFICATE
        }
        is IOException -> Issue.CONNECTION
        is SecurityException -> Issue.SIGNATURE
        else -> default
    }
}

enum class Stage { VERIFY, INDEX, PROCESS, DOWNLOAD, RECEIVE, SEND, VALIDATE, PAIR, CONNECT, INSTALL, SYNC, LINK }
