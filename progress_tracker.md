# Ma'at (ماعت) - Development Progress Tracker

## Current Status: Phase 2 Completed (Ready for Phase 3)

- [x] **Phase 1: Project Scaffolding & Lightweight Gradle Setup**
  - build.gradle (ViewBinding, minimal deps), gradle.properties, AndroidManifest.xml (RTL + FileProvider)
  - AccessibilityHelper.kt

- [x] **Phase 2: Data Models, Sample Assets, Text Normalizer, and SQLite Offline Engine**
  - model/: LawDocument.kt, LawArticle.kt, MemoTemplate.kt, SavedMemo.kt, LegalCase.kt
  - util/ArabicTextNormalizer.kt (tashkeel, alef/hamza/ya/ta-marbuta, Arabic-Indic digits, article-number keys)
  - data/PreferencesManager.kt (content version, ad-free flag, font scale, seeded flag)
  - data/LegalDatabaseHelper.kt (schema, normalized search, favorites, saved memos, cases)
  - data/AssetJsonLoader.kt (transactional seed, background thread, user tables untouched)
  - assets/laws/constitution.json, assets/memos/memo_templates.json, assets/cases/landmark_cases.json

- [ ] **Phase 3: Main Navigation Shell**
  - 4-tab BottomNavigationView, hide/show fragments with NO_HIDE_DESCENDANTS on hidden roots
  - Skeleton layouts for all 4 fragments with accessible top headings

- [ ] **Phase 4: Encyclopedia & Search Screen**
- [ ] **Phase 5: Memo Builder & Arabic PDF Exporter**
- [ ] **Phase 6: Landmark Cases & Legal Principles Screen**
- [ ] **Phase 7: Favorites, Saved Memos & Encyclopedia Expansion**
- [ ] **Phase 8: Monetization & Release Build (AAB)**

## Decisions taken in Phase 2 (deviations from the blueprint)

1. **targetSdk / compileSdk = 36.** Google Play rejects new apps below API 36 since 31 Aug 2026.
2. **`favorites` primary key is (law_id, article_number)**, not `article_id`. Article ids change on every content re-seed, so keying on them loses favorites. The favorites JOIN also matches on (law_id, article_number).
3. **No index on `normalized_text`.** A leading-wildcard `LIKE '%...%'` cannot use an index, so it would only give false comfort. The `article_number_search` index is kept for now because that column is small and the index costs almost nothing, but it is not what makes search fast. Measure real timings on the device in Phase 4 before optimising anything.
4. **New column `articles.article_number_search`** holding the normalized, space-free article key ("53مكرر"), so "المادة ٥٣" and "53 مكرر" both resolve.
5. **Arabic-Indic digits (٠-٩, ۰-۹) are normalized to ASCII** at ingestion and in the query.
6. **`ArabicTextNormalizer.formatArticleNumber()` lives in the normalizer**, not in AccessibilityHelper, so Phase 2 has no dependency on Phase 1. Move it to AccessibilityHelper if you prefer one home for it.
7. **Sample content is deliberately marked.** Only Constitution articles 1, 2 and 53 carry real text; the rest are placeholders and the case entries are labelled illustrative. They must be replaced with verified texts before release.

## Phase 2 review fixes (applied)

1. **SQL precedence bug fixed.** In `searchArticles` and `countArticles` the search conditions are now wrapped in one outer pair of parentheses. Before the fix `AND law_id = ?` bound only to the last `OR` branch, so choosing one law still returned articles from other laws.
2. **`senderCapacity` added** to `SavedMemo`, to `saved_memos.sender_capacity` (`TEXT NOT NULL DEFAULT ''`), and to `saveMemo` / `getMemos`, so the `{{SENDER_CAPACITY}}` slot survives a save and reload. `DB_VERSION` is now 2 and `onUpgrade` adds the column with `ALTER TABLE`, preserving user rows.
3. **Exact article number first.** When the query is an article number, `searchArticles` orders with `CASE WHEN article_number_search = ? THEN 0 ELSE 1 END`, so "53" puts Article 53 above every article whose body happens to contain 53.
4. **Seed guard.** `AssetJsonLoader.seedIfNeeded()` also checks that `laws` is not empty, so a database version bump can never leave the app on an empty encyclopedia even if `CONTENT_VERSION` was forgotten.

## Build pipeline

`.github/workflows/build-apk.yml` builds a debug APK on every push to `main` using GitHub Actions (JDK 17, Gradle 8.7, Android SDK preinstalled on the runner) and uploads `maat-debug-apk` as a workflow artifact.

## Next step (Phase 3)

Create `MainActivity.kt` with four fragments using hide/show, and set
`importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS`
on the root of every hidden fragment, otherwise TalkBack keeps focusing
invisible views.
