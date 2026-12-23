package eu.kanade.tachiyomi.ui.setting.track

import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import eu.kanade.tachiyomi.data.sync.service.GoogleDriveService
import eu.kanade.tachiyomi.util.system.toast
import mihon.app.di.appGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.i18n.sy.SYMR

class GoogleDriveLoginActivity : BaseOAuthLoginActivity() {
    private val googleDriveService by lazy { appGraph.googleDriveService }
    override fun handleResult(uri: Uri) {
        val code = uri.getQueryParameter("code")
        val error = uri.getQueryParameter("error")
        if (code != null) {
            lifecycleScope.launchIO {
                googleDriveService.handleAuthorizationCode(
                    code,
                    this@GoogleDriveLoginActivity,
                    onSuccess = {
                        this@GoogleDriveLoginActivity.toast(SYMR.strings.google_drive_login_success, Toast.LENGTH_LONG)

                        returnToSettings()
                    },
                    onFailure = { error ->
                        this@GoogleDriveLoginActivity.toast(
                            stringResource(SYMR.strings.google_drive_login_failed, error),
                            Toast.LENGTH_LONG,
                        )
                        returnToSettings()
                    },
                )
            }
        } else if (error != null) {
            this@GoogleDriveLoginActivity.toast(
                stringResource(SYMR.strings.google_drive_login_failed, error),
                Toast.LENGTH_LONG,
            )

            returnToSettings()
        } else {
            returnToSettings()
        }
    }
}
