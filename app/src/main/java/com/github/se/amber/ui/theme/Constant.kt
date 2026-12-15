// Written by LaMaier.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.theme

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.se.amber.model.validation.InputValidation

/**
 * App's Constant value
 *
 * E.g. padding, size and any other "Magic Number"
 */

// ------- PADDING -------
val PADDING_NULL = 0.dp
/** Smallest padding: a floating outline label so its background covers the border. */
val PADDING_TINY = 2.dp
val PADDING_MINI = 4.dp

val CAREGIVER_PADDING_SMALL = 8.dp
val CAREGIVER_PADDING_REGULAR = 12.dp
val CAREGIVER_PADDING_MEDIUM = 16.dp
val CAREGIVER_PADDING_BIG = 24.dp
val CAREGIVER_PADDING_ENORMOUS = 48.dp

val PATIENT_PADDING_MINI = 8.dp
val PATIENT_PADDING_SMALL = 16.dp
val PATIENT_PADDING_MEDIUM = 24.dp
val PATIENT_PADDING_BIG = 32.dp
val PATIENT_PADDING_ENORMOUS = 64.dp

/**
 * Preview of padding. Useful to visualize each value
 *
 * The CAREGIVER_PADDING_MEDIUM is a default value.
 */
@Preview(showBackground = true)
@Composable
private fun PaddingPreview() {
  AmberAppTheme(
      content = {
        Text(
            text = "Hello",
            modifier = Modifier.padding(CAREGIVER_PADDING_MEDIUM),
        )
      }
  )
}

// ------- CAREGIVER BUTTON -------
val CAREGIVER_BUTTON_HEIGHT_SMALL = 32.dp
val CAREGIVER_BUTTON_HEIGHT_MEDIUM = 52.dp
val CAREGIVER_BUTTON_HEIGHT_BIG = 64.dp

const val CAREGIVER_BUTTON_WIDTH_MEDIUM = 0.5f
const val CAREGIVER_BUTTON_WIDTH_ENORMOUS = 1f

// ------- PATIENT BUTTON -------
// 56.dp is the smallest target a patient is given, a little above Material's 48.dp minimum.
val PATIENT_BUTTON_HEIGHT_SMALL = 56.dp
val PATIENT_BUTTON_HEIGHT_MEDIUM = 96.dp
val PATIENT_BUTTON_HEIGHT_BIG = 120.dp

val PATIENT_BUTTON_PADDING_BETWEEN = 15.dp

const val PATIENT_BUTTON_WIDTH = 0.7f
const val PATIENT_BUTTON_WIDTH_BIG = 1f

/** Collapsed line count for a text story body before "Show more" appears. */
const val TEXT_STORY_COLLAPSED_MAX_LINES = 4

// ------- BOX -------
// Corner radii, also given to MaterialTheme.shapes (extraSmall to extraLarge) in Theme.kt.
// Prefer MaterialTheme.shapes.<size> in new code.
val ROUND_CORNER_MINI = 8.dp
val ROUND_CORNER_SMALL = 12.dp
val ROUND_CORNER = 16.dp
val ROUND_CORNER_BIG = 24.dp
val ROUND_CORNER_ENORMOUS = 28.dp
val DIVIDER_THICKNESS = 1.dp
val DIVIDER_THICKNESS_PATIENT = 2.dp

// This constant will be renamed BORDER_THICKNESS_CAREGIVER when less Pr are open.
// Currently, this would create too much conflicts.
val BORDER_THICKNESS = 1.dp

// Thicker than the caregiver border: a patient must see the edge of a control at a glance.
val BORDER_THICKNESS_PATIENT = 2.dp

/** Shadow under a filled patient button, so that it reads as something to press. */
val PATIENT_BUTTON_ELEVATION = 2.dp

/** The border of an outlined caregiver button, such as "Only this one" in the delete popup. */
val CAREGIVER_BUTTON_BORDER_WIDTH = 2.dp

// ------- SURFACE -------

val SURFACE_SMALL = 24.dp
val SURFACE_MEDIUM = 48.dp
val SURFACE_BIG = 84.dp

/** How much of its box an icon in a box fills, whatever the size of the box. */
val ICON_IN_BOX = SURFACE_MEDIUM / SURFACE_BIG

// ------- TEXT_FIELD -------
// 56.dp is the minimum height required for the letters to be displayed in full
val TEXT_FIELD_SMALL = 56.dp
val TEXT_FIELD_DEFAULT = 70.dp
val TEXT_FIELD_BIG = 200.dp

// ------- PLACE SEARCH -------
// About four places: the list of places found scrolls past that
val PLACE_LIST_MAX_HEIGHT = 240.dp

// ------- MIN -------
const val MIN_PLACE_QUERY_LENGTH = 3 // The fewest characters a place search needs before it is sent

/** Whether [query] is long enough to send as a place search; shorter ones match too many places. */
fun isPlaceQueryLongEnough(query: String): Boolean = query.trim().length >= MIN_PLACE_QUERY_LENGTH

const val MIN_LINE_DEFAULT = 1

// ------- MAX -------
const val MAX_LINE_DEFAULT = 2
const val MAX_LINE_DESCRIPTION = 5

const val MAX_CHAR_DEFAULT = 20
// The limits themselves are in InputValidation, which the ViewModels enforce
const val MAX_CHAR_DESCRIPTION = InputValidation.DESCRIPTION_MAX_LENGTH
const val MAX_CHAR_TEXT = InputValidation.TEXT_MAX_LENGTH
const val MAX_CHAR_PLACE_SEARCH = InputValidation.PLACE_QUERY_MAX_LENGTH
const val MAX_CHAR_NAME = InputValidation.NAME_MAX_LENGTH
const val MAX_VISIBLE_ITEM = 5 // Number of items visible at once in the Date Pickers

// ------- DATE PICKER CONSTANTS -------

const val DATE_PICKER_LIST_HEIGHT_FRACTION = 0.3f
const val DATE_PICKER_WIDTH_FRACTION = 1f

const val YEAR_RANGE = 100

// ------- WEIGHT -------
const val WEIGHT_ONE = 1f
const val HALF = 0.5f
const val WEIGHT_FIFTEENTH = 0.15f

const val WEIGHT_TWO = 2f

// ------- DIALOG - POPUP --------
const val DIALOG_WIDTH = 0.8f

const val POPUP_DIALOG_MIN_HEIGHT_FOR_ERRORS = 0.2f

/**
 * Shortest a popup gets, as a fraction of the screen height. A popup whose content needs more is
 * taller.
 */
const val POPUP_DIALOG_MIN_HEIGHT_FRACTION = 0.5f

/** Tallest a popup gets, as a fraction of the screen height. */
const val POPUP_DIALOG_MAX_HEIGHT_FRACTION = 0.8f

/** A popup with this minimum height is as tall as its content, as in Figma. */
const val POPUP_DIALOG_FIT_CONTENT = 0f

/**
 * End padding of a custom popup header, as a multiple of the close icon size, so the header stays
 * clear of the IconButton's touch target.
 */
const val POPUP_HEADER_CLOSE_ICON_GAP_MULTIPLIER = 2

// ------- PICTURE ZOOM -------
/** Scale of a picture at its normal size, not zoomed. */
const val PICTURE_NO_ZOOM = 1f

/** How far a picture can be zoomed in its card: enough to see a face in a group photo. */
const val PICTURE_MAX_ZOOM = 4f

/** How far a double tap zooms a picture. */
const val PICTURE_DOUBLE_TAP_ZOOM = 2f

// ------- UPLOAD FORMS -------
/** Space between the fields of the picture, audio and text upload forms. */
val UPLOAD_FORM_SPACING = CAREGIVER_PADDING_MEDIUM

// ------- UPLOAD PICTURE -------
/** Smallest height of the picture shown beside the upload picture buttons once one is picked. */
val UPLOAD_PICTURE_PREVIEW_MIN_HEIGHT = 200.dp

// ------- AUDIO PLAYBACK -------
/** Opacity Material uses for a disabled control. */
const val DISABLED_ALPHA = 0.38f

/** Number of digits used to display the seconds of a playback clock (`m:ss`). */
const val SECOND_FIELD_WIDTH = 2

// ------- AUDIO WAVEFORM -------
val AUDIO_WAVEFORM_HEIGHT = 48.dp

/** None of the waveform has been played yet. */
const val NO_PLAYED_FRACTION = 0f

/** Share of a bar's slot that is filled; the rest is the gap between two bars. */
const val AUDIO_WAVEFORM_BAR_FRACTION = 0.6f

/** Smallest drawn level, so that silence still shows a small bar. */
const val AUDIO_WAVEFORM_MIN_LEVEL = 0.05f

// ------- LOGO -------
val LOGO_SIZE = 48.dp

// ------- NAVIGATION ICON -------
/** Icon size for caregiver tabs. */
val CAREGIVER_ICON_SIZE = 24.dp

/** Icon size for patient tabs. */
val PATIENT_ICON_SIZE = 32.dp

/**
 * Rotation applied to the upload tab's send icon: Material's Send points north-east, this turns it
 * straight up.
 */
const val UPLOAD_TAB_SEND_ICON_ROTATION_DEGREES = -45f

/** Large enough for the searched place to remain visible over map tiles. */
val PATIENT_SEARCH_PIN_SIZE = 48.dp

/** Place icon's tip sits at y=22 of its 24-unit viewport. */
val PATIENT_SEARCH_PIN_ANCHOR = Offset(0.5f, 22f / 24f)

/** Keep the searched place behind memory markers when both share a location. */
const val PATIENT_SEARCH_PIN_Z_INDEX = -1f

// ------- CALENDAR -------
const val CALENDAR_WIDTH_FRACTION = 1f

/** A day cell of the calendar is a square. */
const val CALENDAR_CELL_ASPECT_RATIO = 1f

/** Thickness of the circle drawn around a day of the calendar that has an appointment. */
val CALENDAR_CIRCLE_THICKNESS = 2.dp

// ------- BOARD OF PEOPLE -------
/**
 * Narrowest a person cell of the board of people gets. The grid fits as many columns as it can with
 * cells at least this wide.
 */
val BOARD_OF_PEOPLE_MIN_CELL_WIDTH = 100.dp

// ------- RelatedPersonButton -------

/** Maximum width of the button of a related person: the name wraps beyond it. */
val RELATED_PERSON_BUTTON_MAX_WIDTH = 160.dp

/** Minimum height of the button of a related person: Material's smallest touch target. */
val RELATED_PERSON_BUTTON_MIN_HEIGHT = 48.dp

// ------- GUIDANCE -------
/** Zoom of the route map: a few streets around the patient, so the turns can be seen. */
const val GUIDANCE_MAP_ZOOM = 17f

/** Width of the route line on the map, in pixels. */
const val GUIDANCE_ROUTE_WIDTH = 16f

/** How many rows of memories show before their box scrolls: the half row shows there are more. */
const val MEMORY_ROWS_SHOWN = 3.5f

/** Icon box of a place's row; the memories' card guesses a row's height from it too. */
val GUIDANCE_PLACE_ICON_SIZE = SURFACE_MEDIUM

/** Padding around a place's row; the memories' card guesses a row's height from it too. */
val GUIDANCE_PLACE_ROW_PADDING = PATIENT_PADDING_SMALL
