package com.maat.legal.ui

import android.content.Intent
import android.os.Bundle
import com.maat.legal.R
import com.maat.legal.guide.GuideCatalog
import com.maat.legal.guide.GuideGroup
import com.maat.legal.guide.GuideRole
import com.maat.legal.guide.GuideTopic
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.compose.GuideGroupUi
import com.maat.legal.ui.compose.GuideIndexScreen
import com.maat.legal.ui.compose.GuideProblemUi
import com.maat.legal.ui.compose.GuideRowUi
import com.maat.legal.ui.compose.GuideTopicScreen
import com.maat.legal.ui.compose.GuideTopicUi

/**
 * الدليل الكامل: الفهرس أولًا، ثم موضوع واحد في نسخة تانية من نفس الشاشة، فرجوع النظام يرجع
 * للفهرس كما يتوقع المستخدم. الفهرس يُبنى من السجل الواحد، ومفلتر بدور الحساب.
 *
 * The full guide: the index first, then one topic in a second copy of the same screen, so the
 * system back returns to the index as expected. The index is built from the one registry and
 * filtered by the account's role.
 */
class GuideActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_TOPIC)
        val topic = id?.let { GuideCatalog.topic(it) }
        if (id != null && topic == null) {
            // معرّف موضوع قديم أو محذوف: الشاشة تُغلق بدل أن تُرسم فاضية.
            // An old or removed topic id: the screen closes instead of drawing empty.
            finish()
            return
        }
        title = if (topic == null) getString(R.string.guide_index_title) else getString(topic.title)
        setScreenContent {
            if (topic == null) {
                GuideIndexScreen(
                    intro = getString(R.string.guide_index_intro),
                    groups = indexGroups(),
                    onOpen = { openTopic ->
                        startActivity(
                            Intent(this, GuideActivity::class.java).putExtra(EXTRA_TOPIC, openTopic)
                        )
                    },
                    onReplayTour = { replayTour() }
                )
            } else {
                GuideTopicScreen(topicUi(topic), onReplayTour = { replayTour() })
            }
        }
    }

    /** الجولة تُفتح من هنا بنسخة جديدة، فالإعدادات تبقى تحتها كما هي. */
    /** The tour opens from here as a new copy, so settings stays underneath as it was. */
    private fun replayTour() {
        startActivity(Intent(this, GuideTourActivity::class.java))
    }

    /** دور صاحب الحساب. بلا حساب يُعامَل طالبًا، لأن هذا الدور يرى كل مهام الفهرس. */
    /** The account holder's role. With no account the student role is used, since it sees every task. */
    private fun role(): GuideRole {
        val user = SubmissionService.backend.currentUser() ?: return GuideRole.STUDENT
        if (Accounts.isAdmin(this, user.uid)) return GuideRole.ADMIN
        if (Accounts.isTeacher(this, user.email)) return GuideRole.TEACHER
        return GuideRole.STUDENT
    }

    /** المجموعات الخمس بترتيبها، وكل مجموعة بصفوفها الظاهرة لهذا الدور. */
    /** The five groups in order, each with the rows this role can see. */
    private fun indexGroups(): List<GuideGroupUi> {
        val role = role()
        val order = listOf(
            GuideGroup.START,
            GuideGroup.READ,
            GuideGroup.STUDY,
            GuideGroup.WORK,
            GuideGroup.ACCOUNT
        )
        val topics = GuideCatalog.topicsFor(role)
        return order.mapNotNull { group ->
            val rows = topics.filter { it.group == group }.map { t ->
                GuideRowUi(id = t.id, title = getString(t.title), start = getString(t.start))
            }
            if (rows.isEmpty()) {
                null
            } else {
                GuideGroupUi(id = group.name, heading = getString(group.titleRes), rows = rows)
            }
        }
    }

    /** الموضوع كما تعرضه الشاشة: نصوصه من موارده، لا نسخة مكتوبة هنا. */
    /** The topic as the screen draws it: its text comes from its resources, never a copy written here. */
    private fun topicUi(topic: GuideTopic): GuideTopicUi = GuideTopicUi(
        title = getString(topic.title),
        start = getString(topic.start),
        steps = topic.steps.map { getString(it) },
        heard = topic.heard.map { getString(it) },
        problems = topic.problems.map { GuideProblemUi(getString(it.what), getString(it.fix)) },
        roles = topic.rolesText?.let { getString(it) }
    )

    companion object {
        /** معرّف الموضوع المفتوح، أو لا شيء للفهرس. / The open topic's id, or nothing for the index. */
        const val EXTRA_TOPIC = "guide_topic"
    }
}
