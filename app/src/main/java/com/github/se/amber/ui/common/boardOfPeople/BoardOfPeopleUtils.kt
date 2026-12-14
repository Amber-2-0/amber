// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.boardOfPeople

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.data.media.picture.PersonPhotoRef
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.media.PersonPhoto
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.SURFACE_BIG

/**
 * Text style of a person's name on the board of people.
 *
 * Patient screens need larger text than caregiver ones.
 *
 * @param isPatient Boolean indicating if the user viewing the board is a Patient.
 * @return the typography style to apply to the name.
 */
@Composable
internal fun boardOfPeopleNameTextStyle(isPatient: Boolean = true): TextStyle =
    if (isPatient) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge

/**
 * One person on the board of people: a circular photo and their name, both clickable.
 *
 * @param person the person to display.
 * @param onClick called with the id of the person when the cell is clicked.
 * @param isPatient whether the current user is a patient; decides the name text size.
 * @param modifier modifier to apply to the cell.
 * @param testTag optional test tag of the cell.
 */
@Composable
fun DisplayBoardOfPeoplePerson(
    person: Person = Person(),
    onClick: (String) -> Unit = {},
    isPatient: Boolean = true,
    modifier: Modifier = Modifier,
    testTag: String = "",
) {
  val name = person.nickname?.takeIf { it.isNotBlank() } ?: person.firstName
  Column(
      modifier =
          modifier
              .fillMaxWidth()
              // Clipping before clickable makes the click flash round.
              .clip(CircleShape)
              .clickable { onClick(person.id) }
              .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
  ) {
    PersonPhoto(
        modifier = Modifier.size(SURFACE_BIG),
        model = person.id.takeIf { it.isNotBlank() }?.let(::PersonPhotoRef),
        name = name,
    )
    Text(
        text = name,
        style = boardOfPeopleNameTextStyle(isPatient),
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun DisplayBoardOfPeoplePersonPreview() {
  AmberAppTheme {
    DisplayBoardOfPeoplePerson(person = Person(id = "1", firstName = "Alice"), isPatient = true)
  }
}
