package com.sixchan.client.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.sixchan.client.R
import com.sixchan.client.data.api.CaptchaChallenge
import com.sixchan.client.data.repository.PostDraft
import com.sixchan.client.util.userMessage
import kotlinx.coroutines.launch

/**
 * Bottom-sheet post composer, shared by the new-thread and reply flows.
 *
 * Images are picked with the Android Photo Picker (no storage permission
 * needed) and streamed to the API as multipart uploads. New threads can
 * attach a poll (question + comma-separated options, exactly the shape the
 * server's poll creation accepts). In real API mode the sheet also shows the
 * captcha challenge the write gauntlet requires; demo mode passes a null
 * captcha and skips the block.
 *
 * @param showPollFields adds poll question/options fields (new threads only).
 * @param captcha challenge from GET /api/v1/captcha/new, or null in demo mode.
 * @param onPost performs the upload; the sheet shows a spinner while it runs
 *   and surfaces failures inline (including the server's machine-readable
 *   error codes, phrased by userMessage).
 * @param onPosted invoked once after a successful post, right before the
 *   sheet dismisses itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposerSheet(
    title: String,
    showSubject: Boolean,
    showPollFields: Boolean,
    captcha: CaptchaChallenge?,
    onDismiss: () -> Unit,
    onPosted: () -> Unit,
    onPost: suspend (draft: PostDraft, imageUri: Uri?) -> Result<Unit>,
    prefillComment: String = "",
) {
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf(prefillComment) }
    var attachment by remember { mutableStateOf<Uri?>(null) }
    var nsfw by remember { mutableStateOf(false) }
    var pollQuestion by remember { mutableStateOf("") }
    var pollOptions by remember { mutableStateOf("") }
    var captchaAnswer by remember { mutableStateOf("") }
    var posting by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            attachment = uri
            failure = null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)

            if (showSubject) {
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text(stringResource(R.string.label_subject)) },
                    singleLine = true,
                    enabled = !posting,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.label_name)) },
                singleLine = true,
                enabled = !posting,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it },
                label = { Text(stringResource(R.string.label_comment)) },
                minLines = 4,
                enabled = !posting,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp),
            )

            if (showPollFields) {
                OutlinedTextField(
                    value = pollQuestion,
                    onValueChange = { pollQuestion = it },
                    label = { Text(stringResource(R.string.label_poll_question)) },
                    singleLine = true,
                    enabled = !posting,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pollOptions,
                    onValueChange = { pollOptions = it },
                    label = { Text(stringResource(R.string.label_poll_options)) },
                    supportingText = { Text(stringResource(R.string.label_poll_options_help)) },
                    enabled = !posting,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                attachment?.let { uri ->
                    AsyncImage(
                        model = uri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                }
                OutlinedButton(
                    onClick = {
                        picker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    enabled = !posting,
                ) {
                    Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (attachment == null) R.string.action_attach else R.string.action_replace,
                        ),
                    )
                }
                if (attachment != null) {
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = { attachment = null },
                        enabled = !posting,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_remove_attachment),
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.label_nsfw),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = nsfw, onCheckedChange = { nsfw = it }, enabled = !posting)
            }

            captcha?.let { challenge ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.label_captcha),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                            .padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = challenge.image,
                            contentDescription = stringResource(R.string.cd_captcha),
                            modifier = Modifier.heightIn(max = 120.dp),
                        )
                    }
                    OutlinedTextField(
                        value = captchaAnswer,
                        onValueChange = { captchaAnswer = it },
                        label = { Text(stringResource(R.string.label_captcha_answer)) },
                        singleLine = true,
                        enabled = !posting,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            failure?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Button(
                onClick = {
                    scope.launch {
                        posting = true
                        failure = null
                        val draft = PostDraft(
                            name = name.takeIf { it.isNotBlank() },
                            subject = subject.takeIf { showSubject && it.isNotBlank() },
                            comment = comment,
                            nsfw = nsfw,
                            pollQuestion = pollQuestion.takeIf { showPollFields && it.isNotBlank() },
                            pollOptions = pollOptions.takeIf { showPollFields && it.isNotBlank() },
                            captchaToken = captcha?.token,
                            captchaAnswer = captchaAnswer.takeIf { it.isNotBlank() },
                        )
                        val result = onPost(draft, attachment)
                        posting = false
                        result.fold(
                            onSuccess = { onPosted() },
                            onFailure = { failure = it.userMessage() },
                        )
                    }
                },
                enabled = comment.isNotBlank() &&
                    (captcha == null || captchaAnswer.isNotBlank()) &&
                    !posting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (posting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(stringResource(R.string.action_post))
                }
            }
        }
    }
}
