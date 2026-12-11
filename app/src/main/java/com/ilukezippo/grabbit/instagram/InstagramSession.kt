package com.ilukezippo.grabbit.instagram

import android.content.Context
import com.ilukezippo.grabbit.accounts.SiteSessions
import com.ilukezippo.grabbit.core.Sites

/** Instagram's sign-in, now one of the [SiteSessions]. */
object InstagramSession {
    private val site get() = Sites.byId("instagram")!!
    fun header(ctx: Context): String? = SiteSessions.header(ctx, site)
    fun isLoggedIn(ctx: Context) = SiteSessions.isSignedIn(ctx, site)
    fun save(ctx: Context, header: String) = SiteSessions.save(ctx, site, header)
    fun logout(ctx: Context) = SiteSessions.signOut(ctx, site)
}
