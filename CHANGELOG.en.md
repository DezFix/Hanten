# Changelog

**English** · [Русский](CHANGELOG.md)

Changes since version 3.0.0. Earlier versions are described in the [Russian changelog](CHANGELOG.md).

## 3.0.9

### Fixed
- Crash when opening the page of a book (EPUB, PDF) stored on the device. Delete, Share and file size work there too.
- Crash with extensions that need Zstandard compression. If an extension lacks something else, opening it shows
  a clear error.
- PDF: pages could disappear, or the app crashed, when scrolling back.
- Crash when the network was lost while installing an extension.
- Downloaded: search and the tag filter now apply to books as well.
- Reader settings: removed the "Bookmark" option that had no effect (the bookmark button is in the top bar).
- Ukrainian: the remaining texts are translated. Buttons without captions are announced by screen readers.

## 3.0.8

### Fixed
- More: the "Downloaded" tile is back, with all downloaded manga and novels in one list.
- More: settings search is available in landscape again.

## 3.0.7

### Fixed
- Downloads: a canceled novel no longer starts downloading again.
- Downloads: "Resume" does not start someone else's paused download and respects "Wi-Fi only".
- Background downloads do not fail when Android does not allow the download notification.
- Novels: after a pause the selected chapters are downloaded, not the whole book.
- The log of new chapter checks keeps the last 120 entries and does not grow forever.
- An extension repository opened from a link on a site is added only after confirmation.
- "New chapters": the list updates faster in a large library.
- Notifications about new chapters arrive again: finished titles took up the whole background check queue,
  so the other titles were never checked.

## 3.0.6

### Fixed
- Com-X and other sources with a check: the button for passing the check appears again instead of the message that the content was not found or was removed. The app did not recognise the check page when the site sent it compressed.

## 3.0.5

### Fixed
- Com-X: the app no longer leads to another site, comx.life. It used to be a mirror and now shows ads.
- Com-X: if the image server is unavailable, images are taken from the backup one. Genres are updated (parsers v2026.12.21).
- Sources with a check: if a site asks for a check, the button for it appears at once. Before, the app went through the mirrors instead.
- Reader, manhwa: page cropping removes the white strip on the side even when a page begins with a large empty area.
- Turning animations off also turns them off in the reader, lists, title page and bottom bar.
- Animations run at the right speed if the animation speed is changed in the system.
- Smooth switching of the bottom tabs. It was planned earlier but did not work.
- Reader: the "pull to the next chapter" hint and the "Loading" label do not flicker. Double tap to zoom does not conflict with the two-finger gesture.
- Opening and closing a title: no black flash or second copy of the cover, the page grows out of the card.
- Library: a folder opens from its card, folders and all titles switch smoothly, the loading placeholder matches the view of the list (grid or rows) and does not flicker.
- A pinned bottom bar does not stay hidden.

## 3.0.4

### Fixed
- Com-X: if the site shows a check that the app cannot pass by itself, a button opens it in the built-in browser. After the check the window closes, and titles and chapters open again.
- Source list: the sort button no longer pushes out the ⋮ menu with the source settings. It used to disappear for sources with a long sorting name.

## 3.0.3

### Fixed
- "Today" → "New chapters": only unread chapters released in the last 30 days. If there are none, you can see when the last check was.
- "All" opens a simple list instead of a feed with two blocks. Each row shows which chapters came out, which one you are reading and a "Read" button. It opens the first new chapter at once if the previous one is finished. A swipe marks the chapters as read, and this can be undone. The menu has "mark all as read" and the log of checks (the former feed).
- New chapters go from the newest to the oldest.
- "Today" → ⋮ → settings of the tab: which blocks to show and in what order, and for what period to show new chapters (a week, a month, all time).
- The "New chapters" list works like the library: view, sorting and grouping by day are in the ⋮ menu. Select titles to mark them as read.
- "Today": pulling down no longer scatters cherry blossoms. The check starts only after a long pull and does not repeat if the library was checked a couple of minutes ago.

## 3.0.2

### Fixed
- Title page: fixed a crash in the tracking block when the description was expanded or the list was updated.
- Feed of new chapters: entries follow the release order of chapters, not the order in which the check found them.

## 3.0.1

### Fixed
- Title page: the block with similar titles from the same source is back, as a strip of covers like on "Today".
- Long names are no longer cut: the size of the heading adjusts so that everything fits without splitting words. Very long names, as novels have, take up to 7 lines.
- Tapping the name opens all its variants, the main one and alternatives. Tapping a variant copies it.
- Senkuro and MangaBuff: alternative names no longer get into the description (parsers v2026.11.25.1).
- Battery: the download scheduler does not wake the app every 30 seconds while a download waits for charging, Wi-Fi or a network.
- Battery: a novel that could not be downloaded is paused instead of restarting in a loop.
- Battery: auto-scroll does not run when the reader is minimised.

## 3.0.0

A big update: a new interface built from scratch. All earlier features are in place, and 2.x backups open in 3.0 and the other way round.

### New interface
- New main tab "Today": continue reading, new chapters, coming soon, recent.
- Bottom bar and header: large title, round buttons, outline icons.
- Library with folders: folder color, covers on the card, counters, sorting and list view.
- Catalog: large search field, sources in one card with their type, filter by source language.
- Title page: blurred cover in the header, tabs for info, chapters, pages, bookmarks and similar titles.
- "More": profile, tiles for downloads, history, bookmarks and coming soon, settings with hints, search in settings.
- All settings screens are cards in groups. New sections: appearance, backup and transfer, about.
- Both readers: compact top bar, slider, labelled buttons. Quick themes for novels.
- Search: hints by section, editable query and filters right in the results.
- Unbounded font for headings and Manrope for text, new palette, a choice of accent color and corner rounding.
- New first setup: type of reading, popular sources, trackers, transfer from another app. You can go through it again from "More".

### New features
- Profile: level and experience for reading, titles, avatar frames, achievements, a showcase of three titles, statistics.
- "Coming soon": an estimate of the next chapter from the dates of earlier ones, with a screen by days.
- Library filters: reading, not started, finished, type, release status, in a tracker.
- Smart updates: you can skip completed titles, titles not started and those with unread new chapters.
- Warning about a duplicate when a title is added to the library.
- Badges on covers: status, tracker, completed, reading progress on every card.
- Import of Mihon and Tachiyomi backups (.tachibk): library, folders, history, trackers, a summary of the import.
- Read-aloud for novels in the background, with a player in the notification.
- Animations (full, reduced, off) and Easter eggs that can be turned off in the appearance settings.
- The update window is a bottom panel with the download right in it.
- Optional anonymous error reports: a question during the first setup, can be turned off in "More" → "Services".

### Fixed
- Memory leak: loading source icons kept closed catalog and library screens in memory.
- The first request to a source no longer freezes the interface to detect the User-Agent.
- Settings no longer crash on values of the wrong type from old backups. Restore keeps the types.
- Scheduled backup: if the chosen folder is unavailable, the app folder is used.
- Crash of the language filter in the catalog and of the tab with similar titles.
- Sorting of all titles in the library is now saved.
- Reader: holding a finger in the center no longer opens the panel of modes.
