// Written by MeiliV, with assistance from OpenAI Codex.
// Modified by Alaabrine, with assistance from Grok (xAI) and Composer via Cursor.

package com.github.se.amber.ui.authentication.accountDeletion

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.data.account.AccountDeletionRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.authentication.signOut.PreviewSignOutAuthRepository
import com.github.se.amber.ui.theme.AmberAppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/** Local data source for the delete-account preview. */
private object PreviewDeleteAccountRepository :
    AccountDeletionRepository, ProfileRepository, CareCircleRepository {
  override suspend fun deleteAccount() = Result.success(Unit)

  override suspend fun clearLocalData() = Result.success(Unit)

  override suspend fun clearGoneAccount() = Result.success(Unit)

  override suspend fun finishInterruptedDeletion() = Unit

  override suspend fun createProfile(person: Person, role: Role) = Result.success(Unit)

  override suspend fun updateOnboardingProfile(person: Person, role: Role) =
      error("Preview does not update profiles")

  override suspend fun getCurrentProfile(): Result<UserProfile?> =
      Result.success(UserProfile(uid = "preview-caregiver", role = Role.CAREGIVER))

  override suspend fun getProfile(uid: String): Result<UserProfile?> = Result.success(null)

  override fun newId() = "preview-circle"

  override suspend fun getCircle(circleId: String): Result<CareCircle> =
      Result.success(CareCircle())

  override suspend fun addPerson(circleId: String, person: Person): Result<Person> =
      Result.success(person)
}

/** Always online, so the preview does not read the real network or Firebase. */
private val previewConnectivityMonitor =
    object : ConnectivityMonitor {
      override val isOnline: StateFlow<Boolean> = MutableStateFlow(true)
      override val backOnline = emptyFlow<Unit>()
    }

internal val previewDeleteAccountViewModel =
    DeleteAccountViewModel(
        deletionRepository = PreviewDeleteAccountRepository,
        authRepository = PreviewSignOutAuthRepository,
        profileRepository = PreviewDeleteAccountRepository,
        circleRepository = PreviewDeleteAccountRepository,
        connectivityMonitor = previewConnectivityMonitor,
    )

/** Preview of [DeleteAccountScreen] without Firebase access. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun DeleteAccountScreenPreview() {
  AmberAppTheme(dynamicColor = false) {
    DeleteAccountScreen(viewModel = previewDeleteAccountViewModel)
  }
}
