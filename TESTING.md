# Phone test checklist

The automatic tests check the app's logic and draw its main screens on the build computer
(see the "screenshots" download on each build). They can't run the AI model, the microphone,
the phone's voice or other apps. Those need a real phone. Tick these off on the phone
after installing the latest test build from the Releases page.

The first-launch checks (model download, fast mode, quick actions, Airplane mode) are in
issue #3.

## Chats and history

- [ ] Press and hold a chat: the menu shows Pin to top, Rename, Share chat and Delete.
- [ ] Rename a chat. The new name stays after closing and reopening the app, and after
      sending another message in that chat.
- [ ] Search the history for the name of a file you attached (for example "budget"): the chat
      it was sent in is found.
- [ ] Share chat opens the Share menu with the whole conversation as text (questions,
      answers, sources), with no hidden "thinking" text.
- [ ] Pin a chat from last month. It shows under "Pinned" at the top. Unpin puts it back.
- [ ] Back up chats to a file, save it to Downloads. Delete all chats, then Restore chats
      from a backup: the chats, their photos and their files come back.
- [ ] Restore the same backup again: "Your chats were already up to date."
- [ ] Restore a file that isn't a backup (any other zip): "That file isn't an Off-Grid AI
      backup."
- [ ] Automatic backups (side menu): choose a folder, with a password. A copy appears there at once.
      The next day, after a new message, there is a second one. Rename the folder in Files: the side
      menu then says the last one failed, and choosing the folder again fixes it.
- [ ] Save a template, back up, delete the template, restore: the template comes back and
      the message says "Added 1 saved template."
- [ ] Type in the message box, open Templates and tap "Save message box text": it's added
      to the list without sending.
- [ ] Save a chat as PDF from its menu: the PDF opens and shows the whole chat.
- [ ] Save a chat as Word from its menu: the .docx opens in Word or Google Docs, with "You:" and
      "Off-Grid AI:" in bold and Arabic lines running right to left.
- [ ] Keep chats set to 7 days: chats not opened for longer go away, pinned ones stay. The
      line under it shows how many chats there are and how much room they take.
- [ ] Search chats for a word from an old answer: tapping the result opens the chat at that
      answer, not at the bottom.
- [ ] A chat used on two days shows "Yesterday" and "Today" headings.
- [ ] Type a message, leave the app and come back: the text is still in the box.

## Files and sharing from other apps

- [ ] Tap attach, then pick two or three files at once (long-press the first one in the file
      picker): all are attached. Picking more than three adds the first three and says so.
- [ ] Attach a very long file (a PDF of more than 30 pages or a long book): a note says only its
      first part was read.
- [ ] Attach a Word (.docx) file and ask for a summary. Tables in the file come through.
- [ ] Attach an Excel (.xlsx) file and ask what is in it. Each sheet comes through as rows of cells.
- [ ] Attach a PowerPoint (.pptx) file and ask for a summary. Each slide and its speaker notes come through.
- [ ] Save a long web page as .html and attach it: the AI gets its words, not its code.
- [ ] Attach an e-book (.epub) without DRM and ask about a chapter: the chapters come through in
      order. A shop-locked e-book says it is locked.
- [ ] In Chrome, share a page to "Ask Off-Grid AI": the page title and address go into the
      message box.
- [ ] In the Gallery, share a photo to "Ask Off-Grid AI": it's attached to the next message.
- [ ] Attach a LibreOffice file (.odt, .ods or .odp) and ask what is in it: text, sheet rows and
      slides come through like the Word, Excel and PowerPoint versions.
- [ ] Attach a Rich Text file (.rtf, from WordPad or TextEdit): only its words come through, not
      formatting codes like \fonttbl.
- [ ] In WhatsApp, open a chat, tap More > Export chat > Without media, and share it to
      "Ask Off-Grid AI"; then ask "Summarise this chat". A .zip of text files can also be attached.
- [ ] Attach a calendar invite (.ics) from an email and a contact (.vcf) shared from Contacts:
      the AI answers "When and where is it?" and "What is the phone number?" from them.
- [ ] In Files or Gmail, share an Excel, PowerPoint or .epub file to "Ask Off-Grid AI": it's attached
      and read.
- [ ] Attach a .txt file saved in Windows Notepad as "Unicode" (for example Arabic notes): the
      text comes through instead of "isn't a text file".
- [ ] Share a PDF from Files: it's attached.
- [ ] Share something while the app lock is on: after unlocking, it's still there.
- [ ] Press and hold the app icon: "New chat" opens an empty chat, "Ask by voice" opens an
      empty chat with the microphone listening.

## Voice

- [ ] With "Read answers to spoken questions" on, ask by microphone: the answer is read
      aloud when it's finished. A typed question is not read aloud.
- [ ] The stop button under the answer stops the reading. Tapping the microphone while it
      reads also stops it.
- [ ] With "Hands-free conversation" on: speak a question, it's sent by itself, the answer
      is read, and the microphone opens again. Saying nothing ends it.
- [ ] Reading speed Slower and Fastest change how fast answers are read.
- [ ] Ask for an answer in Arabic and have it read aloud: it's read with an Arabic voice if
      the phone has one (Settings, Text-to-speech), otherwise with the phone's language.
- [ ] Set "Language you speak" to Arabic and speak Arabic: the words come out right. Set it
      back to "Phone's language".

## Settings

- [ ] Length of answers: Short gives one to three sentences; Detailed gives longer answers.
- [ ] How the AI talks: Teacher explains step by step, Coach is encouraging, Expert is
      precise.
- [ ] Stop an answer early, then tap Continue: it carries on from where it stopped.
- [ ] Paste a very long text (several pages) and ask about it: it's read in parts, like a
      long file, without an error.
- [ ] Solve math: "1,200 sq ft to m2" gives 111.48 m2, and "days between 2026-12-20 and
      2027-03-25" gives 95 days.
- [ ] Ask "What time is it in Manila?" and "3 pm Dubai in London?": the answers match a world
      clock, worked out on the phone without the internet.
- [ ] Ask "What is the Hijri date today?" and "When is 1 Ramadan 1448?": the answers match the
      Umm al-Qura calendar (they may be a day off where the month follows the moon sighting).
- [ ] Ask "What is 1,250 AED with VAT?" and "How much VAT is in 525 dirhams?": 1312.50 AED, and
      25 AED of VAT in 525 AED (500 AED before VAT).
- [ ] Ask "What is the time difference between Dubai and London?": 4 hours in winter, 3 in summer.
- [ ] Ask "How many days until Ramadan?" and "How long until Eid al-Adha?": the days from today
      and the date on the Umm al-Qura calendar.
- [ ] Ask "How many days until 1 Ramadan?" and "How old is someone born on 14 May 1990?": the
      answers count from today on the phone.
- [ ] Ask "How many working days between 21 December and 8 January?": 15, Monday to Friday, with
      a note that public holidays are not taken off.
- [ ] Ask "My car uses 8 litres per 100 km, how many km per litre is that?": 12.5 km/l.
- [ ] Ask "What is the monthly payment on a 100,000 AED car loan at 4% for 5 years?": 1841.65 AED
      a month. (A bank quoting a flat rate will give a higher figure.)
- [ ] Ask "How long to save 20,000 AED at 1,500 a month?": 14 months, the last month only needs 500.
- [ ] Ask "Rent went from 80,000 to 92,000 AED, by what percent?": up 15%.
- [ ] Ask "We are 3 and the bill is 450 AED with a 10% tip, how much each?": 165 AED each.
- [ ] Quick actions "Explain simply" and "Make to-do list" give a plain explanation and a
      numbered list of tasks.
- [ ] Under the newest answer, ⋯ > "Translate to Arabic" (or the language last used in
      Translate) sends a translation request; an Arabic answer offers "Translate to English".
- [ ] Text size in chats: Small to Largest changes the chat text only, not the settings
      screen. Tables still fit or scroll sideways.
- [ ] "Anything else the AI should know": write "I live in Dubai, use dirhams" and ask
      "how much is a coffee?". The answer uses dirhams.
- [ ] Hide from screenshots: a screenshot comes out black, and the app shows blank in the
      recent-apps list. With the app lock on, this switch is on and can't be turned off.

## Web answers in Arabic

- [ ] With web answers on, ask "كيف الجو في دبي غداً؟": it looks up Dubai's weather.
- [ ] Ask "ما آخر الأخبار؟" and "كم يساوي ١٠٠ دولار بالدرهم؟": it looks up the news and the
      exchange rate.
- [ ] After the Dubai weather answer, send "وبكرة؟" or "وماذا عن أبوظبي": it looks up the
      weather again for the new day or place.
- [ ] Ask "اكتب رسالة عن الطقس الجميل": it writes the message without going online.

## Sports schedules

- [ ] With the globe on, ask "When do the Lakers play next?": the answer gives the next games
      with dates and times in your own time zone, and an espn.com source is listed.
- [ ] Ask "Did Man City win their last match?": the answer gives the latest result.
- [ ] The answer never says the AI can't check the internet while web search is on.

## Brave Search key

- [ ] Settings > Web search > Brave Search: paste a key and tap Save key. It says "Brave
      accepted the key." A wrong key says Brave refused it.
- [ ] With the key saved and the globe on, ask something only a web page would know (for
      example "What time does Dubai Mall open today?"). Sources under the answer include
      ordinary websites, not only Wikipedia.
- [ ] Remove key: answers go back to the free sources only.

## Old Office files

- [ ] Attach an old Word file (.doc) from Files or Gmail and ask what it says. The answer uses its
      words, and tables come through as rows.
- [ ] Do the same with an old Excel file (.xls) and an old PowerPoint file (.ppt). Ask for a
      total from the sheet, and for the speaker notes of slide 1.
- [ ] Share a .doc, .xls and .ppt into the app from another app: each is attached.
- [ ] A password-locked .doc, .xls or .ppt says it is locked, and the app does not freeze.

## Saved emails

- [ ] Save an email from Gmail or Outlook on a computer as .eml, copy it to the phone and attach
      it. Ask "What does this email want from me?": the answer uses the email's words, and knows
      who sent it and when.
- [ ] Do the same with an Outlook .msg file. The names of its attached files are listed, but
      the files themselves are not read.
- [ ] Share a .eml or .msg into the app from Files: it is attached.

## Sunrise, sunset and Qibla

- [ ] Ask "When is sunrise in Dubai tomorrow?": the time matches a weather app to within a
      minute or two, and the calculator line shows under the answer.
- [ ] Ask "Which way is the Qibla?" with no city: it uses Dubai (the phone's time zone) and says
      about 258 degrees, west-southwest.
- [ ] Ask "sunset in London on 2027-06-21": about 21:21, London time.

## Gratuity and savings

- [ ] Ask "My gratuity after 6 years on 12,000 basic?": the answer uses the calculator and gives
      the amount in dirhams.
- [ ] Ask "10,000 at 4% a year for 5 years, compounded monthly": about 12,210.

## Keyboard and theme

- [ ] Type a question and press Enter: it sends and the keyboard closes, so the answer is in view.
- [ ] Shift+Enter (on a keyboard that has Shift) starts a new line instead of sending.
- [ ] Settings > Theme: Light, Dark and System each change the app at once, and the choice is
      kept after closing the app. The moon or sun in the side menu switches too.

## Answers in the background

- [ ] Ask something long, then switch to another app while it writes. A "Writing your answer"
      notification shows.
- [ ] Wait: a "Your answer is ready" notification arrives with the start of the answer. Tap it:
      the app opens on the finished answer.
- [ ] With app lock on, the ready notification says only "Open Off-Grid AI to read it."
- [ ] On the Samsung, try it with the battery set to "Optimised" and to "Unrestricted". Note
      whether the answer still finishes with the screen off.
- [ ] If Android asks to allow notifications, say No once: the answer still finishes, with no
      notification.

## Model problems

- [ ] With a working model, the Model screen reads normally and shows no "Download again"
      button. (A damaged file can't easily be made on a phone; the virtual phone test covers it.)

## Arabic interface

- [ ] Settings > Language > العربية: the app reopens in Arabic, laid out right to left.
- [ ] The side menu, chat, quick actions (Write email, Translate) and Settings read in Arabic.
- [ ] Numbers stay as 0 to 9, and a calculator line reads "3 + 2 = 5", not backwards.
- [ ] Switch back to English, then to "Phone": the app follows the phone's own language.
- [ ] With the app in Arabic, switch apps mid-answer: the notification is in Arabic.
- [ ] On a fresh install, the setup screen offers the language choice before the download.

## Voice notes and recordings
- [ ] Share a WhatsApp voice note (.opus) to "Ask Off-Grid AI": it is attached as a recording, and
      sending it with no words gets a short summary of what is said.
- [ ] Attach an .mp3 or .m4a from Files: the first answer takes a little longer while the
      listening part of the model loads ("Getting ready to listen…"), later ones are quicker.
- [ ] Ask a question about an Arabic voice note: the answer understands the Arabic.
- [ ] Tools > Record: allow the microphone, speak for 10 seconds, tap Done: the recording is
      attached. Cancel throws it away. A recording under half a second says it was too short.
- [ ] Record or attach something 2 to 3 minutes long: the chat shows "Listening to Voice note, part 1 of 5…"
      and the answer covers the whole recording, not only its start.
- [ ] Something over 5 minutes keeps its first 5 minutes and says so.
- [ ] Press and hold the app icon: "Record a voice note" opens a new chat with the recorder.
- [ ] On the E4B model too, if it is downloaded.

## Calendar, timer, alarm and maps
- [ ] Ask "How do I get to Dubai Mall?": an "Open in Maps" button opens Google Maps at Dubai Mall.
- [ ] Ask "Remind me about the dentist on Tuesday at 10": an "Add to calendar" button shows with
      the right day and time, and tapping it opens the calendar with the event filled in.
- [ ] The answer never says the event was saved; it is saved only when you tap Save in the calendar.
- [ ] Ask "Set a 10 minute timer for the eggs": a "Start 10:00 timer" button opens the clock app.
- [ ] Ask "Wake me at 6:30": a "Set alarm for 06:30" button opens the clock app on that alarm.
- [ ] Ask the same in Arabic: the buttons show, with Arabic labels when the app is in Arabic.
- [ ] Close the app and open the chat again: the buttons are still there.

## Widget and quick settings
- [ ] Press and hold the home screen, Widgets, Off-Grid AI: add the widget. Tapping the bar opens a
      new chat; the microphone asks by voice; the red dot opens the recorder.
- [ ] Switch the phone to dark mode: the widget turns dark and its text stays readable.
- [ ] Pull down the quick settings panel, tap the pencil, add "Ask Off-Grid AI": tapping it closes
      the panel and opens a new chat.

## Answer speed

- Ask a question, open the answer's ⋯ menu and check the speed lines. Close and reopen the app: they are still there.
- Ask the same question with E2B and with E4B and note both numbers.

## Open in email app

- Ask "Write an email to someone@example.com asking for a day off". Tap Open in email app: Gmail (or Samsung Email) opens with the address, subject and text filled in.
- Ask in Arabic, such as "اكتب ايميل لمديري أطلب إجازة". The button shows and the text is in Arabic.

## More calculator units

- Ask "how many grams is 2 tola of gold", "32 psi in bar", "500 calories in kJ" and "150 hp in kW". The answer shows the calculator line.

## Send in WhatsApp

- Ask "Write a WhatsApp message to my landlord that the AC is broken". Tap Send in WhatsApp: WhatsApp opens its contact list with the text ready. Pick a contact and check the text before sending.

## Share as picture

1. Ask anything, then tap ⋯ under the answer and choose **Share as picture**.
2. Pick WhatsApp and check the picture shows the question, the whole answer and the footer.
3. Try an Arabic answer: it should read right to left.
## Phone assistant

1. Settings, Phone assistant, tap **Open phone settings**.
2. Choose Digital assistant app and pick Off-Grid AI. On Samsung, also set Side button, Press and hold, to Digital assistant.
3. Press and hold the side button: Off-Grid AI should open on a new chat.
4. Back in Settings the section should say Off-Grid AI is your phone's assistant.

## Stop from the notification

1. Ask for something long, then switch to another app.
2. Pull down the notification shade: "Writing your answer" has a **Stop** button.
3. Tap it and open the app: the answer stops where it was, with Continue under it.
## Reading a pasted link

1. Copy a news article link (for example from Gulf News or The National) and send "Summarise this" with the link.
2. The status should say "Reading the link…", and the answer should match the article, with the page under Sources.
3. Try a link to a page that needs a sign-in: the answer should say it couldn't read the page.

## Exchange rates offline

1. Turn on flight mode and ask "100 dollars in dirhams": the answer should be 367.25 AED, with the offline note.
2. With internet, ask "500 AED in rupees". Then turn on flight mode and ask again: the answer should use the saved rate and say its date.

## Emergency numbers
1. With a UAE SIM, type "There's a fire in my kitchen" and send. A red card with 999, 998, 997 and 996 should appear under the question at once.
2. Tap 998. The phone app should open with 998 filled in and not call until you press call. Go back.
3. Ask "how big should my emergency fund be". No red card should appear.
## Why the app closed last time
1. If the app ever closes by itself (for example while loading the bigger model), open it again and start a new chat.
2. A card should say why it closed. Tap Share details and send it to yourself; it should hold no chat text.
3. Tap Dismiss. The card should not come back.

## Sharing a web page
1. In Chrome, open a news article, tap Share, and pick Off-Grid AI.
2. The message box should say "Summarise this page:" with the title and address. Tap send; the answer should be about that article.
3. Turn automatic web search off in Settings and send a link again. The answer should say it hasn't seen the page, with a note under it.

## Editing a message with a photo
1. Attach a photo, ask "What is this?", wait for the answer.
2. Long-press your message, tap Edit and ask again. The photo shows above the text box again.
3. Change the words and send. The new answer should talk about the same photo.
4. Start another edit and tap Cancel. The photo goes away from above the text box, and the
   earlier message still shows its photo.
## Answer finishes after swiping the app away
1. Ask something long, like "Write a 400-word story about a falcon".
2. While it is writing, open recent apps and swipe Off-Grid AI away.
3. The "Writing your answer" notification should stay, then change to "Your answer is ready".
4. Tap it. The app opens on that chat with the whole answer.
5. Open the app again while an answer is still being written after a swipe: it shows that chat
   and says the last answer is still being written; the answer appears when ready.

## Sharing several files at once
1. In My Files, select two PDFs and share them to Off-Grid AI. Both are attached.
2. In Gallery, select three photos and share them. The first is attached, with a note that the
   AI looks at one photo at a time.
3. Share a photo from an app that adds a caption. The caption is in the message box.

## 7-Zip and .tar.gz archives
The virtual phone test (`FileReadingTest`) already attaches a .7z, a .tar.gz, a WhatsApp .zip,
a saved email, an Arabic text file and a .rar through the phone's own file sharing, and checks
that the answering notification comes and goes. These steps check real files from real apps.

1. On a computer, put a .txt and a photo in a .7z file (7-Zip or WinRAR) and send it to the phone.
2. Attach it in the app. The note should show the text file under "File:" and count the photo.
3. Do the same with a .tar.gz, and with a .7z locked with a password: the locked one should say
   it is locked. A .rar file should say to save it as .zip or .7z.

## Added on 22 Dec 2026 (virtual phones only so far)
The app is now called Off-Grid AI, with the new icon. These need the real phone and the real model.

1. **Mobile data:** turn Wi-Fi off and start a model download. It should ask first and show the
   size. Close the question: nothing starts. Ask again and allow it: the download starts.
2. **Remember this:** say "Remember that I'm vegetarian". Start a new chat and ask for a quick
   dinner idea: it should be vegetarian. Settings shows the fact and can delete it.
3. **Long chat:** have a chat of 15 or more questions, then ask about something from the first
   one. It should still know.
4. **Faster answers:** time one question with the switch off and on (model screen). Keep it on
   only if answers are quicker and just as good. The ⋯ menu under an answer shows the speed.
5. **Hot phone and low battery:** with the phone hot (charging in the sun) or under 15% battery,
   a notice should say answers may be slower or use more battery.
6. **Find in this chat:** tap the search button at the top, type a word, and move with the arrows.
7. **Saved answers:** save an answer from its ⋯ menu, then open Saved answers in the side menu.
8. **Undo:** delete a chat from the side menu, then tap Undo. The chat comes back with its photos.
9. **Fix grammar with "List the changes":** the answer lists the changes, then the corrected
   text. Tap Copy corrected text and paste it somewhere: only the fixed text is pasted.
10. **To-do list:** paste "renew emirates id before 15 jan, car service due, pay DEWA, book
    dentist" and tap Make to-do list. All four should be in the list.
11. **Scanned PDF:** attach a PDF from a scanner app (or a photo saved as PDF). A note says it is
    a scan, and the AI should answer from what the first page shows.
12. **Large text:** set the phone's font size to the largest. Settings should still fit, with
    choices wrapping onto new lines.
13. **Cheque words:** ask "write 1250.50 AED in words". Check the English and the Arabic.
14. **WhatsApp chat:** export a group chat from WhatsApp (without media) and share the .zip or
    .txt into the app. Ask "What did we decide?". The answer should use the latest messages.
15. **Subtitles:** share an .srt or .vtt file and ask for a summary. It should not mention timings.
16. **TalkBack:** turn on TalkBack, ask a question, and listen. It should say "Writing your answer"
    and then "Your answer is ready".
17. **Backup with a password:** in the side menu, Back up chats to a file, type a password twice
    and save. Then Restore chats from that file: it should ask for the password, refuse a wrong
    one, and open with the right one. Note how long saving and opening take.
18. **Quick switch back:** while the model is loaded, switch to another app for a few seconds and
    come back. Asking again should not reload the model.
19. **Worked-out sums:** ask "How much is 350 AED plus VAT?" (367.50), "Split a 480 AED bill
    between 6 with a 10% tip" (88 each) and "What is the monthly payment on a 120000 AED loan at
    3.5% for 5 years?" (2183.01). The answers should give these exact figures.
20. **Arabic sums:** ask "كم تكلفة البنزين لرحلة 300 كم إذا كانت السيارة تستهلك 7 لتر لكل 100 كم وسعر
    اللتر 2.85 درهم؟". The answer should be 59.85 درهم, in Arabic.
21. **Word count:** paste a paragraph and ask "how many words is this?". Check the count.
22. **Day of the week:** ask "What day of the week is 1 January 2031?" (Wednesday).
23. **What's new:** after installing over the old build, the What's new card shows once, starting
    with worked-out sums.
24. **Ramadan:** ask "How many days until Ramadan?" and "كم يوم باقي على رمضان؟". The phone should
    count to Monday 8 February 2027 (from 22 Dec that is 48 days).
25. **Shift hours:** ask "How many hours is my shift from 9:15 am to 5:40 pm?" (8 hours 25 minutes).
26. **Height:** ask "What is 5 feet 8 inches in cm?" (172.72 cm, never 20.32 cm).
27. **Average:** ask "What is the average of 85, 90 and 78?" (84.33).
28. **Percent of what:** ask "30 is 20% of what?" (150).
29. **Arabic sums:** ask "ما هو متوسط 85 و90 و78؟" and "كم ساعة من 9:15 صباحا إلى 5:40 مساء؟".
    The answers should be in Arabic (84.33, and 8 hours 25 minutes).
30. **Money:** ask "What is 15% of 1250 AED?" (187.50 AED) and "Split 1500 dhs between 3" (500 AED).
31. **Leap year:** ask "Is 2028 a leap year?" (yes) and "هل 2028 سنة كبيسة؟".
32. **Travel and pay:** ask "How long does it take to drive 140 km at 120 km/h?" (1 hour 10
    minutes) and "If I earn 45 AED an hour and work 8 hours a day for 22 days, how much do I earn?"
    (7,920 AED). Ask the pay one in Arabic too: "أكسب 45 درهم في الساعة 8 ساعات يوميا لمدة 22 يوم، كم أكسب؟".
33. **Rooms:** ask "What is the area of a 4 m by 5 m room?" (20 m²) and "How many 60 x 60 cm tiles
    for a 4 m by 5 m room?" (56, about 62 with spare).
34. **Week and clock:** ask "What week number is it?" and "How long until 5:30 pm?". Check them
    against the phone's own clock.
35. **Money sums:** ask "How much is 20% off 150 plus VAT?" (126), "How much is 2500 USD in
    dirhams?" (9181.25 AED) and "I have 200 AED, tickets are 45 each, how many can I buy?" (4,
    with 20 left).
36. **Leaving for a flight:** ask "My flight is at 9:30 pm and I need 3 hours at the airport, when
    should I leave?" (6:30 pm).
37. **Fractions and time:** ask "0.625 as a fraction" (5/8) and "Each task takes 15 minutes, how
    long for 3 tasks?" (45 minutes).
38. **Luggage:** ask "My bag is 27 kg and the limit is 23 kg, how much over?" (4) and the Arabic
    "وزن شنطتي 27 كيلو والحد المسموح 23 كيلو، كم الزيادة؟".
39. **What's new:** after installing over the old build, the card shows once, starting with the
    new money and date sums.
