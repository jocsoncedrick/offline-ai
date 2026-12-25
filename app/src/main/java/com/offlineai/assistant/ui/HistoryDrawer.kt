package com.offlineai.assistant.ui

import android.text.format.DateUtils
import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.chat.AutoBackupChoice
import com.offlineai.assistant.chat.ChatMatch
import com.offlineai.assistant.chat.ChatSearch
import com.offlineai.assistant.chat.ChatSummary

/** The side panel: new chat, search, saved chats by day, and the person's settings. */
@Composable
fun HistoryDrawer(
  summaries: List<ChatSummary>,
  searchResults: List<ChatMatch>?,
  query: String,
  onQueryChange: (String) -> Unit,
  openChatId: String,
  profileName: String,
  onNewChat: () -> Unit,
  onOpen: (String) -> Unit,
  onDelete: (ChatSummary) -> Unit,
  onShare: (ChatSummary) -> Unit,
  onRename: (ChatSummary) -> Unit,
  onPin: (ChatSummary, Boolean) -> Unit = { _, _ -> },
  /** Opens a search result at the message that matched. */
  onOpenMatch: (ChatMatch) -> Unit = { onOpen(it.summary.id) },
  onSavePdf: (ChatSummary) -> Unit = {},
  onSaveWord: (ChatSummary) -> Unit = {},
  onDeleteAll: () -> Unit,
  onOpenModel: () -> Unit,
  onOpenProfile: () -> Unit,
  onBackup: () -> Unit = {},
  onRestore: () -> Unit = {},
  /** Opens the automatic backups; [autoBackup] is how they are set up, or null while off. */
  onAutoBackup: () -> Unit = {},
  autoBackup: AutoBackupChoice? = null,
  /** True when the app shows dark colours now; the moon or sun button switches. */
  darkNow: Boolean = false,
  onToggleTheme: (() -> Unit)? = null,
  /** Answers the person saved; a link above the chats opens them. */
  savedAnswers: List<ChatMatch> = emptyList(),
  lastBackup: Long? = null,
) {
  var showSaved by remember { mutableStateOf(false) }
  val showingSaved = showSaved && savedAnswers.isNotEmpty()
  ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
      Text(
        stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.padding(start = 12.dp, top = 20.dp, bottom = 12.dp),
      )

      Surface(
        onClick = onNewChat,
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(26.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            }
          }
          Spacer(Modifier.size(12.dp))
          Text(
            stringResource(R.string.new_chat_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      if (summaries.isNotEmpty() || query.isNotEmpty()) {
        SearchField(query, onQueryChange)
      }

      // Results of a deleted chat drop out straight away.
      val results = searchResults?.filter { r -> summaries.any { it.id == r.summary.id } }
      when {
        summaries.isEmpty() ->
          Column(Modifier.weight(1f)) {
            Text(
              stringResource(R.string.no_chats_yet),
              modifier = Modifier.padding(12.dp),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DrawerLink(stringResource(R.string.restore_chats), onRestore)
          }
        results != null && results.isEmpty() ->
          Text(
            stringResource(R.string.no_chats_contain, query.trim()),
            modifier = Modifier.weight(1f).padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        results != null ->
          LazyColumn(modifier = Modifier.weight(1f)) {
            items(results, key = { it.summary.id }) { match ->
              ChatRow(
                summary = match.summary,
                snippet = match.snippet,
                selected = match.summary.id == openChatId,
                onOpen = { onOpenMatch(match) },
                onDelete = onDelete,
                onShare = onShare,
                onRename = onRename,
                onPin = onPin,
                onSavePdf = onSavePdf,
                onSaveWord = onSaveWord,
              )
            }
          }
        showingSaved ->
          LazyColumn(modifier = Modifier.weight(1f)) {
            item(key = "back") {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
              ) {
                IconButton(onClick = { showSaved = false }) {
                  Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back_to_chats),
                  )
                }
                Text(
                  stringResource(R.string.saved_answers_title),
                  style = MaterialTheme.typography.titleMedium,
                  modifier = Modifier.semantics { heading() },
                )
              }
            }
            items(savedAnswers, key = { "saved-" + it.messageId }) { match ->
              ChatRow(
                summary = match.summary,
                snippet = match.snippet,
                selected = false,
                onOpen = { onOpenMatch(match) },
                onDelete = onDelete,
                onShare = onShare,
                onRename = onRename,
                onPin = onPin,
                onSavePdf = onSavePdf,
                onSaveWord = onSaveWord,
              )
            }
          }
        else ->
          LazyColumn(modifier = Modifier.weight(1f)) {
            if (savedAnswers.isNotEmpty()) {
              item(key = "saved") {
                Surface(
                  onClick = { showSaved = true },
                  shape = RoundedCornerShape(12.dp),
                  color = Color.Transparent,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  ) {
                    Icon(
                      Icons.Filled.Bookmark,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.size(12.dp))
                    Text(
                      stringResource(R.string.saved_answers, savedAnswers.size.toString()),
                      style = MaterialTheme.typography.titleSmall,
                    )
                  }
                }
              }
            }
            groupedChats(summaries, openChatId, onOpen, onDelete, onShare, onRename, onPin, onSavePdf, onSaveWord)
            item(key = "backup") {
              Column(Modifier.padding(top = 12.dp, bottom = 8.dp)) {
                DrawerLink(stringResource(R.string.backup_chats), onBackup)
                if (summaries.isNotEmpty()) BackupAge(lastBackup)
                DrawerLink(stringResource(R.string.auto_backup), onAutoBackup)
                DrawerNote(autoBackupLine(autoBackup), standsOut = autoBackup?.problem != null)
                DrawerLink(stringResource(R.string.restore_chats), onRestore)
                DrawerLink(stringResource(R.string.delete_all_chats), onDeleteAll)
              }
            }
          }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
      ) {
        Surface(
          onClick = onOpenProfile,
          shape = RoundedCornerShape(12.dp),
          color = Color.Transparent,
          modifier = Modifier.weight(1f),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
          ) {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(34.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                val initial = profileName.trim().firstOrNull()?.uppercaseChar()
                if (initial != null) {
                  Text(initial.toString(), style = MaterialTheme.typography.titleSmall)
                } else {
                  Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                }
              }
            }
            Spacer(Modifier.size(12.dp))
            Column {
              Text(
                profileName.trim().ifEmpty { stringResource(R.string.your_profile) },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                stringResource(R.string.settings_and_profile),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
        if (onToggleTheme != null) {
          IconButton(onClick = onToggleTheme) {
            Icon(
              if (darkNow) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
              contentDescription = stringResource(if (darkNow) R.string.switch_light else R.string.switch_dark),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        IconButton(onClick = onOpenModel) {
          Icon(
            Icons.Outlined.Memory,
            contentDescription = stringResource(R.string.ai_model),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

/** A soft, rounded search box. */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
  Surface(
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.heightIn(min = 44.dp).padding(start = 14.dp, end = 4.dp),
    ) {
      Icon(
        Icons.Outlined.Search,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.size(10.dp))
      BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier.weight(1f).padding(vertical = 10.dp),
        decorationBox = { field ->
          Box {
            if (query.isEmpty()) {
              Text(
                stringResource(R.string.search_chats),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            field()
          }
        },
      )
      if (query.isNotEmpty()) {
        IconButton(onClick = { onQueryChange("") }) {
          Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear_search), modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}

/** The saved chats under "Today", "Yesterday" and older headings. */
private fun LazyListScope.groupedChats(
  summaries: List<ChatSummary>,
  openChatId: String,
  onOpen: (String) -> Unit,
  onDelete: (ChatSummary) -> Unit,
  onShare: (ChatSummary) -> Unit,
  onRename: (ChatSummary) -> Unit,
  onPin: (ChatSummary, Boolean) -> Unit,
  onSavePdf: (ChatSummary) -> Unit,
  onSaveWord: (ChatSummary) -> Unit,
) {
  ChatSearch.sections(summaries).forEach { (heading, chats) ->
    item(key = "heading-$heading") {
      Text(
        historyHeading(heading),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 4.dp),
      )
    }
    items(chats, key = { it.id }) { summary ->
      ChatRow(summary, null, summary.id == openChatId, onOpen, onDelete, onShare, onRename, onPin, onSavePdf, onSaveWord)
    }
  }
}

/**
 * One saved chat. Tap opens it; press and hold offers Pin, Rename, Share, Save as PDF or Word and Delete. During a search the matching
 * words show under the title.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(
  summary: ChatSummary,
  snippet: String?,
  selected: Boolean,
  onOpen: (String) -> Unit,
  onDelete: (ChatSummary) -> Unit,
  onShare: (ChatSummary) -> Unit,
  onRename: (ChatSummary) -> Unit,
  onPin: (ChatSummary, Boolean) -> Unit,
  onSavePdf: (ChatSummary) -> Unit,
  onSaveWord: (ChatSummary) -> Unit,
) {
  var menu by remember { mutableStateOf(false) }
  Box {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .combinedClickable(
            onClickLabel = stringResource(R.string.open_chat),
            onLongClickLabel = stringResource(R.string.chat_options),
            onClick = { onOpen(summary.id) },
            onLongClick = { menu = true },
          ),
    ) {
      Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(
          summary.title,
          style = MaterialTheme.typography.bodyLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        // A match in the first question is often the title too: it is not shown twice.
        if (snippet != null && snippet != summary.title) {
          Text(
            snippet,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
    AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
      DropdownMenuItem(
        text = { Text(stringResource(if (summary.pinned) R.string.unpin else R.string.pin_to_top)) },
        leadingIcon = { Icon(Icons.Outlined.PushPin, null) },
        onClick = {
          menu = false
          onPin(summary, !summary.pinned)
        },
      )
      DropdownMenuItem(
        text = { Text(stringResource(R.string.rename)) },
        leadingIcon = { Icon(Icons.Outlined.Edit, null) },
        onClick = {
          menu = false
          onRename(summary)
        },
      )
      DropdownMenuItem(
        text = { Text(stringResource(R.string.share_chat)) },
        leadingIcon = { Icon(Icons.Outlined.Share, null) },
        onClick = {
          menu = false
          onShare(summary)
        },
      )
      DropdownMenuItem(
        text = { Text(stringResource(R.string.save_pdf)) },
        leadingIcon = { Icon(Icons.Outlined.PictureAsPdf, null) },
        onClick = {
          menu = false
          onSavePdf(summary)
        },
      )
      DropdownMenuItem(
        text = { Text(stringResource(R.string.save_word)) },
        leadingIcon = { Icon(Icons.Outlined.Description, null) },
        onClick = {
          menu = false
          onSaveWord(summary)
        },
      )
      DropdownMenuItem(
        text = { Text(stringResource(R.string.delete)) },
        leadingIcon = { Icon(Icons.Outlined.Delete, null) },
        onClick = {
          menu = false
          onDelete(summary)
        },
      )
    }
  }
}

/** A small text button at the end of the chat list. */
@Composable
private fun DrawerLink(text: String, onClick: () -> Unit) {
  Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier =
      Modifier.clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 8.dp),
  )
}

/**
 * When chats were last backed up. Chats live only on this phone, so a missing or old backup is
 * worth a gentle line under the backup link.
 */
@Composable
private fun BackupAge(lastBackup: Long?) {
  val now = System.currentTimeMillis()
  val text =
    if (lastBackup == null) stringResource(R.string.never_backed_up)
    else stringResource(R.string.last_backup, DateUtils.getRelativeTimeSpanString(lastBackup, now, DateUtils.DAY_IN_MILLIS).toString())
  val old = lastBackup == null || BackupReminder.isOld(lastBackup, now)
  DrawerNote(text, standsOut = old)
}

/** A quiet line under a [DrawerLink], in a warmer colour when it needs a look. */
@Composable
private fun DrawerNote(text: String, standsOut: Boolean) {
  Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = if (standsOut) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 4.dp),
  )
}

/** Whether a backup is old enough to point out. */
object BackupReminder {
  const val OLD_AFTER_DAYS = 30

  fun isOld(lastBackup: Long, now: Long): Boolean = now - lastBackup > OLD_AFTER_DAYS * 24L * 60 * 60 * 1000
}

/** A history heading from [ChatSearch.sections], in the app's language. */
@Composable
fun historyHeading(heading: String): String =
  when (heading) {
    ChatSearch.PINNED -> stringResource(R.string.heading_pinned)
    "Today" -> stringResource(R.string.heading_today)
    "Yesterday" -> stringResource(R.string.heading_yesterday)
    "Previous 7 days" -> stringResource(R.string.heading_week)
    "Previous 30 days" -> stringResource(R.string.heading_month)
    "Older" -> stringResource(R.string.heading_older)
    else -> heading
  }
