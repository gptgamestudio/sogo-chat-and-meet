package com.example.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.UserProfile
import com.example.ui.common.AllEmojisPickerDialog
import com.example.ui.common.SogoEmojiTextHelper
import com.example.ui.localization.SOGO_COMMON_COUNTRIES
import com.example.ui.localization.SOGO_SUPPORTED_LANGUAGES
import com.example.ui.theme.AlertRed
import com.example.ui.theme.BurgundyDark
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.MatteBlackCard
import com.example.ui.theme.MatteBlackSurface
import com.example.ui.theme.OffWhiteText
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.PhilippineGold
import com.example.ui.theme.SecondaryMuted
import java.util.Calendar
import java.util.GregorianCalendar

object BirthdayValidator {
    fun isLeapYear(year: Int): Boolean {
        return (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
    }

    fun daysInMonth(year: Int, month: Int): Int {
        return when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> 0
        }
    }

    fun isValidCalendarDate(year: Int, month: Int, day: Int): Boolean {
        if (year < 1900 || month !in 1..12) return false
        val maxDay = daysInMonth(year, month)
        return day in 1..maxDay
    }

    fun parseBirthday(birthday: String?): Triple<Int, Int, Int>? {
        if (birthday.isNullOrBlank()) return null
        val parts = birthday.trim().split("-")
        if (parts.size != 3) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        if (!isValidCalendarDate(year, month, day)) return null
        return Triple(year, month, day)
    }

    fun calculateAge(
        birthYear: Int,
        birthMonth: Int,
        birthDay: Int,
        now: Calendar = Calendar.getInstance()
    ): Int? {
        if (!isValidCalendarDate(birthYear, birthMonth, birthDay)) return null
        val birthDate = GregorianCalendar(birthYear, birthMonth - 1, birthDay).apply {
            isLenient = false
        }
        val today = GregorianCalendar(
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH),
            now.get(Calendar.DAY_OF_MONTH)
        )
        if (birthDate.after(today)) return null

        var age = today.get(Calendar.YEAR) - birthYear
        val curMonth = today.get(Calendar.MONTH) + 1
        val curDay = today.get(Calendar.DAY_OF_MONTH)
        if (curMonth < birthMonth || (curMonth == birthMonth && curDay < birthDay)) {
            age--
        }
        return age
    }

    fun isEligibleAdult(
        birthYear: Int,
        birthMonth: Int,
        birthDay: Int,
        now: Calendar = Calendar.getInstance()
    ): Boolean {
        val age = calculateAge(birthYear, birthMonth, birthDay, now) ?: return false
        return age in 18..120
    }
}

private val PERSONALITY_OPTIONS = listOf(
    "Romantic & Thoughtful",
    "Ambivert & Friendly",
    "Extrovert & Outgoing",
    "Introvert & Deep Thinker",
    "Adventurous & Spontaneous",
    "Ambitious & Driven",
    "Chill & Laidback",
    "Foodie & Coffee Lover",
    "Creative & Artistic",
    "Family-Oriented"
)

private val INTEREST_OPTIONS = listOf(
    "Coffee & Kape",
    "Travel & Beach",
    "Music & OPM",
    "Foodie & Dining",
    "Fitness & Gym",
    "Art & Photography",
    "Movies & Series",
    "Karaoke & Singing",
    "Gaming & Tech",
    "Hiking & Nature",
    "Nightlife & Events",
    "Cooking & Baking"
)

private val RELATIONSHIP_STATUS_OPTIONS = listOf(
    "Single",
    "Open to Dating",
    "It's Complicated",
    "Divorced",
    "Widowed",
    "Prefer not to say"
)

private val LOOKING_FOR_OPTIONS = listOf(
    "Serious Dating & Relationship",
    "Friendship & Chat",
    "Casual Dating",
    "Long-Term Partner",
    "Networking & Community"
)

private val AVATAR_PRESETS = listOf(
    "https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=600&q=80",
    "https://images.unsplash.com/photo-1517841905240-472988babdf9?auto=format&fit=crop&w=600&q=80",
    "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?auto=format&fit=crop&w=600&q=80",
    "https://images.unsplash.com/photo-1524504388940-b1c1722653e1?auto=format&fit=crop&w=600&q=80",
    "https://images.unsplash.com/photo-1500648767791-00dcc994a43e?auto=format&fit=crop&w=600&q=80",
    "https://images.unsplash.com/photo-1494790108377-be9c29b29330?auto=format&fit=crop&w=600&q=80"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MemberProfileSetupScreen(
    initialProfile: UserProfile? = null,
    defaultDisplayName: String = "",
    defaultPhotoUrl: String? = null,
    isSaving: Boolean = false,
    isUpdatingPhoto: Boolean = false,
    photoStatusMessage: String? = null,
    onInstantPhotoSelected: ((String) -> Unit)? = null,
    externalErrorMessage: String? = null,
    onDismissError: () -> Unit = {},
    onSaveProfile: (
        displayName: String,
        birthday: String,
        age: Int,
        gender: String,
        country: String,
        city: String,
        photoUrl: String?,
        aboutMe: String,
        personality: String,
        interests: List<String>
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onSaveFullProfile: ((
        displayName: String,
        birthday: String,
        age: Int,
        gender: String,
        country: String,
        city: String,
        photoUrl: String?,
        aboutMe: String,
        personality: String,
        interests: List<String>,
        relationshipStatus: String?,
        lookingFor: String?
    ) -> Unit)? = null,
    onSaveGlobalLanguages: ((languages: List<String>, preferredLanguage: String) -> Unit)? = null,
    onSignOut: () -> Unit = {},
    onClose: (() -> Unit)? = null
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) PhilippineGold else palette.burgundy
    var displayName by remember(initialProfile?.userId, defaultDisplayName) {
        mutableStateOf(
            SogoEmojiTextHelper.safeTruncate(initialProfile?.displayName ?: defaultDisplayName, 50)
        )
    }
    var photoUrl by remember(initialProfile?.userId, defaultPhotoUrl) {
        val candidatePhoto = initialProfile?.photoUrl ?: defaultPhotoUrl
        mutableStateOf(
            candidatePhoto?.takeIf { it.isNotBlank() && it.length <= 65000 } ?: AVATAR_PRESETS[0]
        )
    }
    var gender by remember(initialProfile?.userId) {
        mutableStateOf(SogoEmojiTextHelper.safeTruncate(initialProfile?.gender ?: "Female", 30))
    }
    var relationshipStatus by remember(initialProfile?.userId) {
        mutableStateOf(SogoEmojiTextHelper.safeTruncate(initialProfile?.relationshipStatus ?: "Single", 40))
    }
    var lookingFor by remember(initialProfile?.userId) {
        mutableStateOf(SogoEmojiTextHelper.safeTruncate(initialProfile?.lookingFor ?: LOOKING_FOR_OPTIONS[0], 60))
    }
    var country by remember(initialProfile?.userId) {
        mutableStateOf(SogoEmojiTextHelper.safeTruncate(initialProfile?.country ?: "Philippines", 60))
    }
    var city by remember(initialProfile?.userId) {
        mutableStateOf(SogoEmojiTextHelper.safeTruncate(initialProfile?.city ?: "Makati", 60))
    }
    var aboutMe by remember(initialProfile?.userId) {
        mutableStateOf(TextFieldValue(initialProfile?.aboutMe ?: ""))
    }
    var showAboutMeEmojiPicker by remember { mutableStateOf(false) }
    var selectedPersonality by remember(initialProfile?.userId) {
        mutableStateOf(initialProfile?.personality ?: PERSONALITY_OPTIONS[0])
    }
    var selectedInterests by remember(initialProfile?.userId) {
        mutableStateOf(initialProfile?.interests ?: listOf("Coffee & Kape", "Travel & Beach"))
    }
    var selectedLanguages by remember(initialProfile?.userId) {
        mutableStateOf(
            initialProfile?.languages?.takeIf { it.isNotEmpty() } ?: listOf("English")
        )
    }
    var preferredLanguage by remember(initialProfile?.userId) {
        mutableStateOf(initialProfile?.preferredLanguage?.ifBlank { "en" } ?: "en")
    }
    var localErrorMessage by remember { mutableStateOf<String?>(null) }

    // Birthday and Age State: restore saved birthday when editing, default to 24 years ago for new users
    val today = remember { Calendar.getInstance() }
    val parsedBirthday = remember(initialProfile?.userId, initialProfile?.birthday) {
        BirthdayValidator.parseBirthday(initialProfile?.birthday)
    }
    val defaultYear = today.get(Calendar.YEAR) - 24
    val defaultMonth = today.get(Calendar.MONTH) + 1
    val defaultDay = today.get(Calendar.DAY_OF_MONTH)
        .coerceAtMost(BirthdayValidator.daysInMonth(defaultYear, defaultMonth))

    var birthYear by remember(initialProfile?.userId, initialProfile?.birthday) {
        mutableIntStateOf(parsedBirthday?.first ?: defaultYear)
    }
    var birthMonth by remember(initialProfile?.userId, initialProfile?.birthday) {
        mutableIntStateOf(parsedBirthday?.second ?: defaultMonth)
    }
    var birthDay by remember(initialProfile?.userId, initialProfile?.birthday) {
        mutableIntStateOf(parsedBirthday?.third ?: defaultDay)
    }

    val maxDaysInSelectedMonth by remember {
        derivedStateOf { BirthdayValidator.daysInMonth(birthYear, birthMonth) }
    }
    val isValidBirthDate by remember {
        derivedStateOf { BirthdayValidator.isValidCalendarDate(birthYear, birthMonth, birthDay) }
    }
    val calculatedAge by remember {
        derivedStateOf { BirthdayValidator.calculateAge(birthYear, birthMonth, birthDay) }
    }
    val isAdultEligible by remember {
        derivedStateOf { BirthdayValidator.isEligibleAdult(birthYear, birthMonth, birthDay) }
    }
    val birthdayString = "%04d-%02d-%02d".format(birthYear, birthMonth, birthDay)

    var imageLoadFailed by remember(photoUrl) { mutableStateOf(false) }

    val photoPickerController = rememberProfilePhotoPickerController(
        cropAspect = PhotoCropAspect.PROFILE_CIRCLE
    ) { dataUri ->
        localErrorMessage = null
        imageLoadFailed = false
        photoUrl = dataUri
        onInstantPhotoSelected?.invoke(dataUri)
    }
    val isPhotoBusy = photoPickerController.isProcessing || isUpdatingPhoto
    val displayedPhotoError = localErrorMessage ?: photoPickerController.errorMessage

    if (photoPickerController.showSourceChooser) {
        ProfilePhotoSourceDialog(
            onDismiss = { photoPickerController.dismissChooser() },
            onChooseGallery = { photoPickerController.launchGalleryPicker() },
            onTakePhoto = { photoPickerController.launchCameraCapture() }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (onClose != null) {
                        IconButton(
                            onClick = { if (!isSaving) onClose() },
                            enabled = !isSaving,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("edit_profile_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = PhilippineGold
                            )
                        }
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = PhilippineGold,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (initialProfile == null) "Member Profile Setup" else "Edit Profile",
                            color = OffWhiteText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    }
                },
                actions = {
                    if (initialProfile == null) {
                        OutlinedButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PhilippineGold),
                            modifier = Modifier.testTag("setup_sign_out_button")
                        ) {
                            Text("Sign Out", fontSize = 12.sp)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BurgundyDark)
            )
        },
        containerColor = if (palette.isDark) Color(0xFF0F0E11) else palette.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header Card
            Card(
                colors = CardDefaults.cardColors(containerColor = palette.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "SOGO CHAT AND MEET",
                        color = accentHeader,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Global 18+ Social Connection & Private Communication",
                        color = palette.textMuted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Profile Photo Section (tap circle/badge for source chooser, or pick Gallery / Take Photo directly)
            Box(
                contentAlignment = Alignment.BottomEnd,
                modifier = Modifier.size(126.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .border(3.dp, PhilippineGold, CircleShape)
                        .background(MatteBlackCard)
                        .clickable(enabled = !isPhotoBusy) { photoPickerController.openChooser() },
                    contentAlignment = Alignment.Center
                ) {
                    if (isPhotoBusy) {
                        CircularProgressIndicator(color = PhilippineGold, modifier = Modifier.size(36.dp))
                    } else if (photoUrl.isBlank() || imageLoadFailed) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "Tap to Add Photo",
                                tint = PhilippineGold,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Add Photo",
                                color = PhilippineGold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        AsyncImage(
                            model = photoUrl,
                            contentDescription = "Profile Photo",
                            contentScale = ContentScale.Crop,
                            onError = { imageLoadFailed = true },
                            onSuccess = { imageLoadFailed = false },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(PhilippineGold)
                        .border(2.dp, MatteBlackCard, CircleShape)
                        .clickable(enabled = !isPhotoBusy) { photoPickerController.openChooser() }
                        .testTag("upload_photo_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Upload or Take Photo",
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { photoPickerController.launchGalleryPicker() },
                    enabled = !isPhotoBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accentHeader),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("choose_gallery_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isPhotoBusy) "Processing..." else "Gallery",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedButton(
                    onClick = { photoPickerController.launchCameraCapture() },
                    enabled = !isPhotoBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accentHeader),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("take_camera_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Take Photo",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (photoStatusMessage != null && displayedPhotoError == null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "✓ $photoStatusMessage",
                    color = OnlineGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("profile_photo_saved_status")
                )
            }

            if (displayedPhotoError != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = displayedPhotoError,
                    color = AlertRed,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Or tap a quick avatar preset below",
                color = palette.textMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )

            // Preset Avatars Row
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AVATAR_PRESETS.forEachIndexed { index, presetUrl ->
                    val isSelected = photoUrl == presetUrl
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) PhilippineGold else palette.outline,
                                shape = CircleShape
                            )
                            .clickable(enabled = !isPhotoBusy) {
                                imageLoadFailed = false
                                photoUrl = presetUrl
                                onInstantPhotoSelected?.invoke(presetUrl)
                            }
                    ) {
                        AsyncImage(
                            model = presetUrl,
                            contentDescription = "Preset $index",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Display Name
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = SogoEmojiTextHelper.safeTruncate(it, 50) },
                label = { Text("Display Name") },
                placeholder = { Text("e.g., Maya Morales") },
                leadingIcon = {
                    Icon(Icons.Default.Person, contentDescription = null, tint = accentHeader)
                },
                supportingText = {
                    Text(
                        text = "${displayName.length}/50",
                        color = palette.textMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.End
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PhilippineGold,
                    unfocusedBorderColor = palette.outline,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    focusedLabelColor = accentHeader,
                    unfocusedLabelColor = palette.textMuted
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_display_name_input")
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Birthday and Automatically Calculated Age (Requirement 2)
            Card(
                colors = CardDefaults.cardColors(containerColor = palette.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Cake,
                            contentDescription = null,
                            tint = accentHeader,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Birthday & Age Verification (18+ Mandatory)",
                            color = accentHeader,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Date Selectors: Month, Day (clamped to month/leap-year), Year
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Month Dropdown
                        MonthDropdown(
                            selectedMonth = birthMonth,
                            onMonthSelected = { newMonth ->
                                birthMonth = newMonth
                                val maxDay = BirthdayValidator.daysInMonth(birthYear, newMonth)
                                if (birthDay > maxDay) birthDay = maxDay
                            },
                            modifier = Modifier.weight(1.3f)
                        )

                        // Day Dropdown (only valid calendar days for selected month/year)
                        DayDropdown(
                            selectedDay = birthDay,
                            maxDays = maxDaysInSelectedMonth,
                            onDaySelected = { birthDay = it },
                            modifier = Modifier.weight(0.9f)
                        )

                        // Year Dropdown
                        YearDropdown(
                            selectedYear = birthYear,
                            onYearSelected = { newYear ->
                                birthYear = newYear
                                val maxDay = BirthdayValidator.daysInMonth(newYear, birthMonth)
                                if (birthDay > maxDay) birthDay = maxDay
                            },
                            modifier = Modifier.weight(1.1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Calculated Age Display Badge (Read-Only)
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isAdultEligible) Color(0xFF1E2819) else Color(0xFF380E14)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (isAdultEligible) Color(0xFF4CAF50) else Color(0xFFE53935),
                                RoundedCornerShape(12.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isAdultEligible) Icons.Default.CheckCircle else Icons.Default.Error,
                                contentDescription = null,
                                tint = if (isAdultEligible) Color(0xFF4CAF50) else Color(0xFFE53935),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (isValidBirthDate && calculatedAge != null) {
                                        "Calculated Age: $calculatedAge Years Old"
                                    } else {
                                        "Invalid Birth Date"
                                    },
                                    color = if (isAdultEligible) Color(0xFF81C784) else Color(0xFFFF8A80),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = when {
                                        !isValidBirthDate -> "Select a valid calendar birth date."
                                        isAdultEligible -> "Verified 18+ eligibility ($birthdayString)"
                                        else -> "Ineligible. Must be at least 18 years old to join."
                                    },
                                    color = OffWhiteText,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Gender Selection
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Gender",
                    color = accentHeader,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Female", "Male", "Non-Binary").forEach { g ->
                        val isSelected = gender == g
                        FilterChip(
                            selected = isSelected,
                            onClick = { gender = g },
                            label = { Text(g) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PhilippineGold,
                                selectedLabelColor = Color.Black,
                                containerColor = palette.surface,
                                labelColor = palette.textPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Relationship Status Selection
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Relationship Status",
                    color = accentHeader,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    RELATIONSHIP_STATUS_OPTIONS.forEach { status ->
                        val isSelected = relationshipStatus == status
                        FilterChip(
                            selected = isSelected,
                            onClick = { relationshipStatus = status },
                            label = { Text(status, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BurgundyDark,
                                selectedLabelColor = PhilippineGold,
                                containerColor = palette.surface,
                                labelColor = palette.textPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = if (isSelected) PhilippineGold else palette.outline
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Looking For Selection
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Looking For",
                    color = accentHeader,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LOOKING_FOR_OPTIONS.forEach { goal ->
                        val isSelected = lookingFor == goal
                        FilterChip(
                            selected = isSelected,
                            onClick = { lookingFor = goal },
                            label = { Text(goal, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PhilippineGold,
                                selectedLabelColor = Color.Black,
                                containerColor = palette.surface,
                                labelColor = palette.textPrimary
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Location: Country & City (No GPS)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = country,
                    onValueChange = { country = SogoEmojiTextHelper.safeTruncate(it, 60) },
                    label = { Text("Country") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = accentHeader)
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PhilippineGold,
                        unfocusedBorderColor = palette.outline,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedLabelColor = accentHeader,
                        unfocusedLabelColor = palette.textMuted
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    value = city,
                    onValueChange = { city = SogoEmojiTextHelper.safeTruncate(it, 60) },
                    label = { Text("City (Optional)") },
                    placeholder = { Text("e.g. Makati") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PhilippineGold,
                        unfocusedBorderColor = Color.DarkGray,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedLabelColor = accentHeader,
                        unfocusedLabelColor = palette.textMuted
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Country Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SOGO_COMMON_COUNTRIES.forEach { presetCountry ->
                    val selected = country.equals(presetCountry, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { country = presetCountry },
                        label = { Text(presetCountry, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BurgundyDark,
                            selectedLabelColor = PhilippineGold,
                            containerColor = palette.surface,
                            labelColor = palette.textPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("setup_country_chip_${presetCountry.lowercase().replace(" ", "_")}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Languages Spoken
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = null,
                        tint = accentHeader,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Languages Spoken",
                        color = accentHeader,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SOGO_SUPPORTED_LANGUAGES.forEach { lang ->
                        val isSelected = selectedLanguages.any { it.equals(lang.displayName, ignoreCase = true) }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedLanguages = if (isSelected) {
                                    (selectedLanguages.filterNot { it.equals(lang.displayName, ignoreCase = true) })
                                        .ifEmpty { listOf(lang.displayName) }
                                } else {
                                    (selectedLanguages + lang.displayName).distinct()
                                }
                            },
                            label = { Text(lang.displayName, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PhilippineGold,
                                selectedLabelColor = Color.Black,
                                containerColor = palette.surface,
                                labelColor = palette.textPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("setup_language_chip_${lang.code}")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Preferred Interface & Translation Language
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Translate,
                        contentDescription = null,
                        tint = accentHeader,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Preferred Language & Translation",
                        color = accentHeader,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SOGO_SUPPORTED_LANGUAGES.forEach { lang ->
                        val isSelected = preferredLanguage.equals(lang.code, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = { preferredLanguage = lang.code },
                            label = { Text("${lang.nativeName} (${lang.displayName})", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BurgundyDark,
                                selectedLabelColor = PhilippineGold,
                                containerColor = palette.surface,
                                labelColor = palette.textPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("setup_pref_lang_chip_${lang.code}")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Personality Archetype
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Psychology,
                        contentDescription = null,
                        tint = accentHeader,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Personality",
                        color = accentHeader,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PERSONALITY_OPTIONS.forEach { trait ->
                        val isSelected = selectedPersonality == trait
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedPersonality = trait },
                            label = { Text(trait, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BurgundyDark,
                                selectedLabelColor = PhilippineGold,
                                containerColor = palette.surface,
                                labelColor = palette.textPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = if (isSelected) PhilippineGold else palette.outline
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Interests Chips
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = accentHeader,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Interests & Passions",
                        color = accentHeader,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    INTEREST_OPTIONS.forEach { interest ->
                        val isSelected = selectedInterests.contains(interest)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedInterests = if (isSelected) {
                                    selectedInterests - interest
                                } else {
                                    selectedInterests + interest
                                }
                            },
                            label = { Text(interest, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PhilippineGold,
                                selectedLabelColor = Color.Black,
                                containerColor = palette.surface,
                                labelColor = palette.textPrimary
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (showAboutMeEmojiPicker) {
                AllEmojisPickerDialog(
                    title = "Add Emoji to About Me",
                    selectedEmoji = null,
                    dismissOnSelect = false,
                    onDismiss = { showAboutMeEmojiPicker = false },
                    onEmojiSelected = { emoji ->
                        aboutMe = SogoEmojiTextHelper.insertAtCursor(aboutMe, emoji, 500)
                    }
                )
            }

            // About Me (Bio)
            OutlinedTextField(
                value = aboutMe,
                onValueChange = { aboutMe = SogoEmojiTextHelper.clampTextFieldValue(it, 500) },
                label = { Text("About Me") },
                placeholder = { Text("Tell members what makes you unique, your passions, or what you're looking for...") },
                minLines = 3,
                maxLines = 5,
                trailingIcon = {
                    IconButton(
                        onClick = { showAboutMeEmojiPicker = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("setup_about_me_emoji_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEmotions,
                            contentDescription = "Add emoji to About Me",
                            tint = accentHeader
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PhilippineGold,
                    unfocusedBorderColor = palette.outline,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    focusedLabelColor = accentHeader,
                    unfocusedLabelColor = palette.textMuted
                ),
                shape = RoundedCornerShape(16.dp),
                supportingText = {
                    Text(
                        text = "${aboutMe.text.length}/500",
                        color = palette.textMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.End
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_about_me_input")
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Privacy Assurance Note
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = accentHeader,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Your email address and precise GPS coordinates are never made public.",
                    color = palette.textMuted,
                    fontSize = 11.sp
                )
            }

            val visibleError = localErrorMessage ?: externalErrorMessage
            if (visibleError != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF380E14)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFFE53935), RoundedCornerShape(12.dp))
                        .testTag("profile_setup_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Error,
                            contentDescription = null,
                            tint = Color(0xFFFF8A80),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = visibleError,
                            color = OffWhiteText,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Submit Button (loading state driven strictly by ViewModel isSaving so failed saves always reset)
            Button(
                onClick = {
                    val safeAge = calculatedAge
                    when {
                        displayName.isBlank() -> {
                            localErrorMessage = "Please enter your display name."
                        }
                        country.isBlank() -> {
                            localErrorMessage = "Please enter your country."
                        }
                        !isValidBirthDate || safeAge == null -> {
                            localErrorMessage = "Please select a valid calendar birth date."
                        }
                        !isAdultEligible -> {
                            localErrorMessage = "You must be at least 18 years old to join SOGO CHAT AND MEET."
                        }
                        else -> {
                            localErrorMessage = null
                            onDismissError()
                            val cleanRelationship = relationshipStatus.trim().takeIf { it.isNotBlank() }?.let {
                                SogoEmojiTextHelper.safeTruncate(it, 40)
                            }
                            val cleanLookingFor = lookingFor.trim().takeIf { it.isNotBlank() }?.let {
                                SogoEmojiTextHelper.safeTruncate(it, 60)
                            }
                            onSaveGlobalLanguages?.invoke(selectedLanguages, preferredLanguage)
                            if (onSaveFullProfile != null) {
                                onSaveFullProfile(
                                    displayName,
                                    birthdayString,
                                    safeAge,
                                    gender,
                                    country,
                                    city,
                                    photoUrl,
                                    aboutMe.text,
                                    selectedPersonality,
                                    selectedInterests,
                                    cleanRelationship,
                                    cleanLookingFor
                                )
                            } else {
                                onSaveProfile(
                                    displayName,
                                    birthdayString,
                                    safeAge,
                                    gender,
                                    country,
                                    city,
                                    photoUrl,
                                    aboutMe.text,
                                    selectedPersonality,
                                    selectedInterests
                                )
                            }
                        }
                    }
                },
                enabled = isAdultEligible && displayName.isNotBlank() && !isSaving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PhilippineGold,
                    contentColor = Color.Black,
                    disabledContainerColor = Color(0xFF333333),
                    disabledContentColor = Color.Gray
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("submit_profile_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(24.dp))
                } else {
                    Text(
                        text = if (isAdultEligible) "Enter SOGO CHAT AND MEET" else "Must Be 18+ To Join",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonthDropdown(
    selectedMonth: Int,
    onMonthSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val monthNames = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = monthNames.getOrElse(selectedMonth - 1) { "Jan" },
            onValueChange = {},
            readOnly = true,
            label = { Text("Month", fontSize = 11.sp) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PhilippineGold,
                unfocusedBorderColor = palette.outline,
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(palette.surface)
        ) {
            monthNames.forEachIndexed { index, name ->
                DropdownMenuItem(
                    text = { Text(name, color = palette.textPrimary) },
                    onClick = {
                        onMonthSelected(index + 1)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayDropdown(
    selectedDay: Int,
    maxDays: Int,
    onDaySelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedDay.toString(),
            onValueChange = {},
            readOnly = true,
            label = { Text("Day", fontSize = 11.sp) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PhilippineGold,
                unfocusedBorderColor = palette.outline,
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(palette.surface)
        ) {
            (1..maxDays).forEach { day ->
                DropdownMenuItem(
                    text = { Text(day.toString(), color = palette.textPrimary) },
                    onClick = {
                        onDaySelected(day)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YearDropdown(
    selectedYear: Int,
    onYearSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val years = remember { (currentYear - 80..currentYear - 10).toList().reversed() }
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedYear.toString(),
            onValueChange = {},
            readOnly = true,
            label = { Text("Year", fontSize = 11.sp) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PhilippineGold,
                unfocusedBorderColor = palette.outline,
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(palette.surface)
        ) {
            years.forEach { yr ->
                DropdownMenuItem(
                    text = { Text(yr.toString(), color = palette.textPrimary) },
                    onClick = {
                        onYearSelected(yr)
                        expanded = false
                    }
                )
            }
        }
    }
}
