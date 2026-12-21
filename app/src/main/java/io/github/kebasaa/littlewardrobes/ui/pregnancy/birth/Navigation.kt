package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.ui.common.ChangeScreen
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyRecordRoute
import kotlinx.serialization.Serializable

/**
 * "The baby is born": completes an ongoing pregnancy. For one that is completed, the birth of a baby that
 * was set aside.
 */
@Serializable
data class BirthRoute(val pregnancyId: String)

/** Adds the pregnancy of a child who already has a profile, or links one that is there. */
@Serializable
data class LinkPregnancyRoute(val childId: String)

/**
 * From a pregnancy to the child; one line in ui/pregnancy/Navigation.kt. [onOpenProfile] makes a profile the
 * current one and shows it.
 */
internal fun NavGraphBuilder.birthGraph(navController: NavController, onOpenProfile: (ProfileKey) -> Unit) {
    composable<BirthRoute> {
        ChangeScreen(onBack = { navController.navigateUp() }) {
            BirthFormScreen(
                onBack = { navController.navigateUp() },
                onBorn = { childId -> onOpenProfile(ProfileKey(ProfileKind.CHILD, childId)) },
            )
        }
    }
    composable<LinkPregnancyRoute> {
        ChangeScreen(onBack = { navController.navigateUp() }) {
            LinkPregnancyScreen(
                onBack = { navController.navigateUp() },
                // The page of the pregnancy takes the place of the form, for the first entry.
                onLinked = { pregnancyId ->
                    navController.navigate(PregnancyRecordRoute(pregnancyId)) {
                        popUpTo<LinkPregnancyRoute> { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
    }
}
