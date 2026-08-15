package com.rakaa.wear.debug

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController

/**
 * No-op in release: the trace recorder (and the route it would register) does not
 * exist in this build variant. Signature must match app/src/debug's implementation
 * since RakaaNavHost calls it unconditionally.
 */
@Suppress("UNUSED_PARAMETER")
fun NavGraphBuilder.debugRoutes(navController: NavHostController) = Unit
