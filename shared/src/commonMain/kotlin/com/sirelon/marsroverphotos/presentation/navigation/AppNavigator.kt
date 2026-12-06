package com.sirelon.marsroverphotos.presentation.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey

class AppNavigator(
    val backStack: NavBackStack<NavKey>
) {
    /**
     * Pushes [destination] unless it is already on top: two equal entries share a contentKey and
     * crash NavDisplay's SaveableStateHolder ("Key used multiple times"). A warm app receiving the
     * deep link for the screen it shows, or a fast double-tap, would otherwise push one.
     */
    fun navigate(destination: AppDestination) {
        if (backStack.lastOrNull() == destination) return
        backStack.add(destination)
    }

    fun replaceTop(destination: AppDestination) {
        if (backStack.isEmpty()) {
            backStack.add(destination)
        } else {
            backStack[backStack.lastIndex] = destination
        }
    }

    /**
     * Sends the top entry on to [destination]: the exit for a screen that found nothing to show.
     * When [destination] is already in the stack, the entries above it are removed instead, so the
     * user lands on the copy that is there. A second equal entry would crash NavDisplay (see
     * [navigate]).
     */
    fun redirectTop(destination: AppDestination) {
        val existing = backStack.indexOf(destination)
        if (existing < 0) {
            replaceTop(destination)
        } else {
            while (backStack.lastIndex > existing) {
                backStack.removeLastOrNull()
            }
        }
    }

    fun selectTopLevel(destination: AppDestination) {
        replaceStack(listOf(destination))
    }

    /**
     * Opens [link] that came from outside the app: a URL, a notification tap or the widget. The
     * stack is replaced by [DeepLink.backStack], so Back walks the screens the app itself would
     * have passed through.
     */
    fun openFromOutside(link: DeepLink) {
        replaceStack(link.backStack())
    }

    /**
     * Opens [link] tapped inside the app. A tab (Rovers, Dig, Favorites, Popular, About) replaces the
     * stack, the same as a tab-bar tap; every other screen is pushed on top of what the user is
     * looking at, so Back returns there.
     */
    fun open(link: DeepLink) {
        val destination = link.toDestination()
        if (destination in topLevelDestinations) selectTopLevel(destination) else navigate(destination)
    }

    /**
     * Opens a link that arrived as text from remote content: an app deep link through [open], an
     * `https` page through [openWeb]. Anything else is ignored — callers only offer links that pass
     * [isOpenableLink].
     */
    fun openLink(link: String, openWeb: (String) -> Unit) {
        val deepLink = parseDeepLink(link)
        when {
            deepLink != null -> open(deepLink)
            isOpenableLink(link) -> openWeb(link)
        }
    }

    /**
     * Swaps the whole stack for [stack]. The bottom entry is overwritten rather than the stack
     * cleared, so the stack is never empty in between.
     */
    private fun replaceStack(stack: List<AppDestination>) {
        while (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
        if (backStack.isEmpty()) {
            backStack.add(stack.first())
        } else {
            backStack[0] = stack.first()
        }
        backStack.addAll(stack.drop(1))
    }

    fun goBack(): Boolean {
        if (backStack.size <= 1) {
            return false
        }
        backStack.removeLastOrNull()
        return true
    }
}

/** The destinations the tab bar / rail switches between. */
private val topLevelDestinations = setOf(
    AppDestination.Rovers,
    AppDestination.Dig,
    AppDestination.Favorite,
    AppDestination.Popular,
    AppDestination.About,
)

val LocalAppNavigator = staticCompositionLocalOf<AppNavigator> {
    error("AppNavigator not provided")
}

// Nullable + static: the scope is provided once by SharedTransitionLayout and never changes, so
// static avoids per-read invalidation; the null default lets previews/tests render screens that use
// sharedPhoto/sharedFavorite without a SharedTransitionLayout (the modifiers no-op when it's null).
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

// Provided by screens that run their own AnimatedContent layout transition (e.g. Mission Info
// compact ↔ expanded). Null-defaulted so sharedRoverImage/sharedRoverName no-op in previews.
val LocalMissionLayoutAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

// androidx.lifecycle.compose.dropUnlessResumed only covers zero-arg handlers. Nav callbacks
// declared on entries (onNavigateToPhotos: (Long) -> Unit, onNavigateToImages: (String, Set<String>)
// -> Unit, ...) need the same guard — reads the same per-entry LocalLifecycleOwner, so it drops the
// call exactly when the entry it's declared in is no longer RESUMED (mid pop/push transition),
// which is what keeps a fast double-tap from pushing two entries.
@Composable
fun <T> dropUnlessResumed(block: (T) -> Unit): (T) -> Unit {
    val lifecycleOwner = LocalLifecycleOwner.current
    return remember(lifecycleOwner) {
        { arg: T ->
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) block(arg)
        }
    }
}

@Composable
fun <A, B> dropUnlessResumed(block: (A, B) -> Unit): (A, B) -> Unit {
    val lifecycleOwner = LocalLifecycleOwner.current
    return remember(lifecycleOwner) {
        { a: A, b: B ->
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) block(a, b)
        }
    }
}
