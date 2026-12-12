package me.acardia.amalor.ui.about

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.acardia.amalor.R
import top.yukonga.miuix.kmp.nav.gesture.WindowNavigationEventBridge

private enum class SupportMethod(@StringRes val title: Int, @DrawableRes val icon: Int) {
    WECHAT(R.string.about_support_wechat, R.drawable.ic_wechat),
    ALIPAY(R.string.about_support_alipay, R.drawable.ic_alipay),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SupportDevelopmentSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var selectedMethod by rememberSaveable { mutableStateOf<SupportMethod?>(null) }

    fun dismissDialogWithToast(@StringRes message: Int) {
        selectedMethod = null
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        WindowNavigationEventBridge()
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.about_support_development),
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineMedium,
            )
            SupportMethod.entries.forEach { method ->
                Button(onClick = { selectedMethod = method }, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(method.icon), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(method.title))
                }
            }
        }
    }

    selectedMethod?.let { method ->
        AlertDialog(
            onDismissRequest = { selectedMethod = null },
            title = { Text(stringResource(method.title)) },
            text = {
                when (method) {
                    SupportMethod.WECHAT -> Image(
                        painter = painterResource(R.drawable.wechat_reward_qrcode),
                        contentDescription = stringResource(R.string.about_wechat_reward_qrcode),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    )
                    SupportMethod.ALIPAY -> Text(
                        text = stringResource(R.string.about_alipay_support_instructions),
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { dismissDialogWithToast(R.string.about_support_declined) }) {
                    Text(stringResource(R.string.about_support_decline))
                }
            },
            confirmButton = {
                TextButton(onClick = { dismissDialogWithToast(R.string.about_support_thanks) }) {
                    Text(stringResource(R.string.about_support_confirm))
                }
            },
        )
    }
}
