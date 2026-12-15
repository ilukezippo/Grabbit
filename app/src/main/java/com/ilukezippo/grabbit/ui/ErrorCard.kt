package com.ilukezippo.grabbit.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ilukezippo.grabbit.R
import com.ilukezippo.grabbit.accounts.SiteLoginActivity
import com.ilukezippo.grabbit.core.Sites

/** The error message, plus "Sign in to <site>" when signing in would fix it; after signing in, [onSignedIn] retries. */
@Composable
fun ErrorCard(e: GrabState.Error, onSignedIn: () -> Unit) {
    val ctx = LocalContext.current
    val site = e.signInSite?.let { Sites.byId(it) }
    val login = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) onSignedIn()
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(G.red.copy(alpha = .12f)).padding(14.dp)) {
            Icon(Icons.Rounded.ErrorOutline, null, tint = G.red); Spacer(Modifier.width(10.dp))
            Text(e.message, color = G.text, fontSize = 14.sp)
        }
        if (e.viewPost != null) GradientButton({ login.launch(com.ilukezippo.grabbit.instagram.PostViewerActivity.intent(ctx, e.viewPost)) }, Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.OpenInBrowser, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.viewer_open))
        }
        if (site != null) GradientButton({ login.launch(SiteLoginActivity.intent(ctx, site.id)) }, Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Login, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.sign_in_to, site.name))
        }
    }
}
