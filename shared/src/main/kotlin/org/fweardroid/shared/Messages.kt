package org.fweardroid.shared

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.fweardroid.core.*
import org.fweardroid.shared.R.string as S

@Composable fun t(@StringRes res: Int, vararg args: Any) = stringResource(res, *args)

/** Keep unknown anti-feature IDs visible for third-party repositories. */
@StringRes fun warningLabel(id: String): Int? = when (id) {
    "Ads" -> S.warning_ads
    "DisabledAlgorithm" -> S.warning_weak_signature
    "KnownVuln" -> S.warning_known_risk
    "NoSourceSince" -> S.warning_no_source
    "NonFreeAdd" -> S.warning_addons
    "NonFreeAssets" -> S.warning_assets
    "NonFreeDep" -> S.warning_dependencies
    "NonFreeNet" -> S.warning_service
    "Tracking" -> S.warning_tracking
    "TetheredNet" -> S.warning_server
    else -> null
}

@Composable fun warningText(ids: List<String>) = ids.map { id ->
    warningLabel(id)?.let { t(it) } ?: id.singleLine(80)
}.joinToString(" · ")

@StringRes fun Issue.label(): Int = when (this) {
    Issue.CONNECTION -> S.err_connection
    Issue.TIMEOUT -> S.err_timeout
    Issue.CERTIFICATE -> S.err_certificate
    Issue.PROTOCOL -> S.err_protocol
    Issue.NEW_QR -> S.err_new_qr
    Issue.WRONG_CODE -> S.err_wrong_code
    Issue.DECLINED -> S.err_declined
    Issue.CLAIMED -> S.err_claimed
    Issue.LIMIT -> S.err_limit
    Issue.BUSY -> S.err_busy
    Issue.BAD_ADDRESS -> S.err_bad_address
    Issue.BAD_REPO -> S.err_bad_repo
    Issue.REPO_CONFLICT -> S.err_repo_conflict
    Issue.DUPLICATE -> S.err_duplicate
    Issue.BAD_PIN -> S.err_bad_pin
    Issue.SIGNATURE -> S.err_signature
    Issue.INDEX -> S.err_index
    Issue.OLD_INDEX -> S.err_old_index
    Issue.HASH -> S.err_hash
    Issue.TOO_LARGE -> S.err_too_large
    Issue.NO_SPACE -> S.err_no_space
    Issue.INVALID_APK -> S.err_invalid_apk
    Issue.WRONG_DEVICE -> S.err_wrong_device
    Issue.DOWNGRADE -> S.err_downgrade
    Issue.INCOMPATIBLE -> S.err_incompatible
    Issue.WRONG_VARIANT -> S.err_variant
    Issue.INSTALL_FAILED -> S.err_install_failed
    Issue.PERMISSION -> S.err_permission
    Issue.ADB_PAIR -> S.err_adb_pair
    Issue.ADB_CONNECT -> S.err_adb_connect
    Issue.ADB_INSTALL -> S.err_adb_install
    Issue.NO_INSTALLER -> S.err_no_installer
    Issue.NO_CAMERA -> S.err_no_camera
    Issue.CANCELLED -> S.err_cancelled
    Issue.GENERIC -> S.err_generic
}

@StringRes fun Stage.label(): Int = when (this) {
    Stage.VERIFY -> S.stage_verify
    Stage.INDEX -> S.stage_index
    Stage.PROCESS -> S.stage_process
    Stage.DOWNLOAD -> S.stage_download
    Stage.RECEIVE -> S.stage_receive
    Stage.SEND -> S.stage_send
    Stage.VALIDATE -> S.stage_validate
    Stage.PAIR -> S.stage_pair
    Stage.CONNECT -> S.stage_connect
    Stage.INSTALL -> S.stage_install
    Stage.SYNC -> S.stage_sync
    Stage.LINK -> S.stage_link
}
