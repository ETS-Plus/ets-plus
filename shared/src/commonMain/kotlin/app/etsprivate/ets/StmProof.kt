package app.etsprivate.ets

import androidx.compose.runtime.Composable
import app.etsprivate.ui.platform.PlatformScreens

const val STM_PROOF_URL = "https://signets-ens.etsmtl.ca/Secure/DocPreuveSTM.aspx"

@Composable
fun StmProofScreen(onBack: () -> Unit, onOpenInBrowser: () -> Unit) {
    PlatformScreens.stmProof?.invoke(onBack, onOpenInBrowser)
}

@Composable
fun RefundsList(onOpen: (String) -> Unit) {
    PlatformScreens.refundsList?.invoke(onOpen)
}
