package com.maat.legal.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maat.legal.data.Db
import com.maat.legal.lawyer.ClientRow
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * شاشة الموكلين: البحث بالاسم أو الكود، وإضافة موكل بكود متولّد لوحده.
 *
 * The clients screen: search by name or code, and adding a client with a generated code.
 */
@HiltViewModel
class LawyerViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    /**
     * [addedCode] هو الكود اللي اتولد لآخر موكل اتضاف، والشاشة بتقوله للمحامي عشان يعرفه.
     * [duplicate] بتقول إن الكود اتكرر، وده مش المفروض يحصل، فشبكة الأمان بس.
     *
     * [addedCode] is the code generated for the last client added, and the screen says it back to the
     * lawyer. [duplicate] says the code repeated, which should never happen: it is only the safety net.
     */
    data class UiState(
        val query: String = "",
        val clients: List<ClientRow> = emptyList(),
        val loading: Boolean = true,
        val addedCode: String = "",
        val duplicate: Boolean = false,
        val needsName: Boolean = false,
        /** فيه صفحة تانية من الأرشيف؟ / Is there another page of the archive? */
        val hasMore: Boolean = false,
        /** الصفحة التانية بتتحمّل. / The next page is loading. */
        val loadingMore: Boolean = false,
        /** وصلنا للحد الآمن اللي الشاشة بتحمله، والباقي بالبحث. / The safe bound; the rest is a search. */
        val capReached: Boolean = false,
        /** كام موكل اتضاف في آخر صفحة، والإجمالي اللي على الشاشة. / The last page added, and the total. */
        val addedCount: Int = 0,
        val totalCount: Int = 0
    )

    internal companion object {
        /** صفحة الأرشيف الواحدة. / One page of the archive. */
        const val PAGE = com.maat.legal.data.LawyerStore.PAGE_SIZE

        /**
         * الحد الآمن لصفوف الأرشيف اللي بتترسم في الشاشة مرة واحدة. الأرشيف كله بيتوصل من البحث
         * بالاسم أو الكود، فالحد ده مش سقف على الوصول، هو سقف على اللي بيتحمل في الذاكرة والرسم.
         *
         * The safe bound on archive rows drawn at once. The whole archive is reached through a search
         * by name or code, so this bounds what is held and drawn, not what is reachable.
         */
        const val MAX_LOADED = 300
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var loadJob: Job? = null
    private var pagesJob: Job? = null

    /**
     * رقم البحث الحالي. بيزيد أول ما النص يتغير، مش لما البحث يبدأ بعد مهلة الكتابة، عشان الطلبات
     * اللي بتتطلب في المهلة دي تبقى معروفة إنها من غير صاحب.
     *
     * The number of the current search. It goes up the moment the text changes, not when the search
     * starts after the typing pause, so requests made inside that pause are known to have no owner.
     */
    private var generation = 0

    /**
     * رقم البحث اللي صفوفه على الشاشة. الصفحة بتتطلب بس لما الاتنين يتساووا: النص اللي المحامي
     * شايفه هو نفسه اللي الصفوف بتاعته، والإزاحة بتتحسب على صفوف بتخصه.
     *
     * The number of the search whose rows are on screen. A page is requested only while the two are
     * equal: the text the lawyer sees is the one the rows belong to, and the offset is counted over
     * its own rows.
     */
    private var shownGeneration = 0

    /** الضغط مرتين على «إضافة» بيعمل موكل واحد. / Two taps on "add" write one client. */
    private var adding = false

    /**
     * في التست بس: قراءة الأرشيف بتتستبدل، عشان طلبين متداخلين يتحكموا فيهم من غير الاعتماد على
     * سرعة الجهاز. في التطبيق بتبان null، والقراءة بتروح للمخزن.
     *
     * Tests only: the archive read is replaced, so two overlapping requests are driven without
     * depending on how fast the machine is. In the app it stays null and the read goes to the store.
     */
    internal var searchOverride: ((String, Int, Int) -> List<ClientRow>)? = null

    private fun read(query: String, limit: Int, offset: Int): List<ClientRow> =
        searchOverride?.invoke(query, limit, offset) ?: Db.lawyer(context).search(query, limit, offset)

    init {
        load(_state.value.query)
    }

    fun onQueryChange(query: String) {
        // ملكية الطلب بتتحسم هنا، أول ما النص يتغير: الطلب اللي في السكة بيتلغى ورقمه بيبطل، فأي
        // صفحة تتطلب في مهلة الكتابة بتترمي بدل ما تتحسب بالبحث الجديد على إزاحة قديمة.
        // The request's ownership is settled here, the moment the text changes: the request in flight
        // is dropped and its number stops counting, so a page requested inside the typing pause is
        // thrown away instead of being read with the new search on an old offset.
        val mine = ++generation
        loadJob?.cancel()
        pagesJob?.cancel()
        _state.value = _state.value.copy(query = query, needsName = false, loadingMore = false)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            // مهلة صغيرة: المحامي بيكتب بالصوت أو بالإيد، ومش عايزين قراءة لكل حرف.
            // A short pause: the lawyer types by voice or by hand, and one read per letter is waste.
            delay(200)
            load(query, mine)
        }
    }

    fun refresh() = load(_state.value.query)

    /**
     * بيضيف موكل. الاسم لازم، والباقي اختياري. الكود بيتولد هنا، ولو اتكرر (مش المفروض) الشاشة
     * بتقول للمحامي بدل ما تضيف ملف بكود مكرر.
     *
     * Adds a client. The name is required and the rest is optional. The code is generated here, and
     * if it repeats (it should not) the screen tells the lawyer instead of adding a file with a
     * duplicate code.
     */
    fun addClient(name: String, fatherName: String, phone: String, onAdded: (String) -> Unit) {
        if (name.isBlank()) {
            _state.value = _state.value.copy(needsName = true)
            return
        }
        // ضغطتين بسرعة على «إضافة» كانوا بيسجلوا موكلين بنفس الاسم بكودين. الحارس بيسيب واحدة.
        // Two quick taps on "add" wrote two clients with the same name and two codes. The guard
        // leaves one.
        if (adding) return
        adding = true
        viewModelScope.launch {
            val id = try {
                withContext(Dispatchers.IO) {
                    Db.lawyer(context).addClient(name.trim(), fatherName.trim(), phone.trim())
                }
            } finally {
                adding = false
            }
            if (id == null) {
                _state.value = _state.value.copy(duplicate = true)
                return@launch
            }
            val code = withContext(Dispatchers.IO) { Db.lawyer(context).client(id)?.code.orEmpty() }
            _state.value = _state.value.copy(addedCode = code, duplicate = false, needsName = false)
            load(_state.value.query)
            onAdded(id)
        }
    }

    /**
     * بتحمّل صفحة الأرشيف الأولى للبحث الحالي. كل صفحة بتتقري بحد وإزاحة من الاستعلام، وبنقرا
     * صف زيادة عن الصفحة عشان نعرف إن فيه كمان من غير استعلام تاني.
     *
     * Loads the first page of the archive for the current search. Each page is read with its own
     * limit and offset, and one row more than the page is read so "there is more" is known without a
     * second query.
     */
    private fun load(query: String, mine: Int = ++generation) {
        // طلب اتأجل وبقى من غير صاحب: النص اتغير تاني قبل ما يبدأ.
        // A deferred request that lost its owner: the text changed again before it started.
        if (mine != generation) return
        loadJob?.cancel()
        pagesJob?.cancel()
        loadJob = viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) { read(query, PAGE + 1, 0) }
            // بحث أحدث اشتغل واحنا في السكة: النتيجة دي بتاعة بحث قديم ومش بتتحط.
            // A newer search started while this was running: this result belongs to an older one.
            if (mine != generation) return@launch
            shownGeneration = mine
            _state.value = _state.value.copy(
                clients = rows.take(PAGE),
                hasMore = rows.size > PAGE,
                capReached = false,
                addedCount = 0,
                totalCount = 0,
                loading = false,
                loadingMore = false
            )
        }
    }

    /**
     * بتحمّل الصفحة اللي بعدها وتضيفها على اللي على الشاشة. الأرشيف بيوصل لآخره، والصفحات بتتقري
     * بإزاحة من الاستعلام، فمفيش صف بيتكرر أو بيتوه.
     *
     * Loads the next page and adds it to what is on screen. Pages are read by offset from the same
     * query, so a page never mixes with another search. The order is total, so pages line up while
     * the archive does not change; a client edited between two pages moves in that order, and the
     * next search shows it in its new place.
     */
    fun loadMore() {
        val current = _state.value
        if (current.loadingMore || !current.hasMore) return
        // النص اتغير والصفحة الجديدة لسه ما وصلتش: مفيش صفحة تتطلب على صفوف مش بتاعة البحث الحالي.
        // The text changed and the new first page has not landed: no page is requested over rows that
        // belong to a different search.
        if (shownGeneration != generation) return
        if (current.clients.size >= MAX_LOADED) {
            // الحد الآمن: الباقي بيتوصل بالبحث، والشاشة بتقول كده بدل ما تفضل تسحب صفوف.
            // The safe bound: the rest is reached by search, and the screen says so.
            _state.value = current.copy(hasMore = false, capReached = true, loadingMore = false)
            return
        }
        val mine = generation
        _state.value = current.copy(loadingMore = true)
        pagesJob?.cancel()
        pagesJob = viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) {
                read(current.query, PAGE + 1, current.clients.size)
            }
            if (mine != generation) return@launch
            val room = MAX_LOADED - _state.value.clients.size
            val more = rows.take(PAGE).take(room)
            val bound = _state.value.clients.size + more.size >= MAX_LOADED
            // لسه فيه صفوف في الأرشيف ما اتحمّلوش؟ / Are there archive rows still not loaded?
            val left = rows.size > more.size
            val after = _state.value.clients + more
            _state.value = _state.value.copy(
                clients = after,
                hasMore = left && !bound,
                capReached = left && bound,
                // الشاشة بتعلن اللي اتضاف والإجمالي، فقارئ الشاشة ما بيسيبش المحامي يخمّن فين راح.
                // The screen announces what was added and the total, so the reader does not leave the
                // lawyer guessing where the page went.
                addedCount = more.size,
                totalCount = after.size,
                loadingMore = false
            )
        }
    }
}
