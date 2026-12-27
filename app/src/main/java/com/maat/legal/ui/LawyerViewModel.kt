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
        val loadingMore: Boolean = false
    )

    private companion object {
        /** صفحة الأرشيف الواحدة. / One page of the archive. */
        const val PAGE = com.maat.legal.data.LawyerStore.PAGE_SIZE
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var loadJob: Job? = null

    init {
        load(_state.value.query)
    }

    fun onQueryChange(query: String) {
        _state.value = _state.value.copy(query = query, needsName = false)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            // مهلة صغيرة: المحامي بيكتب بالصوت أو بالإيد، ومش عايزين قراءة لكل حرف.
            // A short pause: the lawyer types by voice or by hand, and one read per letter is waste.
            delay(200)
            load(query)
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
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) {
                Db.lawyer(context).addClient(name.trim(), fatherName.trim(), phone.trim())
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
    private fun load(query: String) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) {
                Db.lawyer(context).search(query, limit = PAGE + 1, offset = 0)
            }
            _state.value = _state.value.copy(
                clients = rows.take(PAGE),
                hasMore = rows.size > PAGE,
                loading = false,
                loadingMore = false
            )
        }
    }

    /**
     * بتحمّل الصفحة اللي بعدها وتضيفها على اللي على الشاشة. الأرشيف بيوصل لآخره، والصفحات بتتقري
     * بإزاحة من الاستعلام، فمفيش صف بيتكرر أو بيتوه.
     *
     * Loads the next page and adds it to what is on screen. The archive is reached to its end, and
     * pages are read by offset from the query, so no row repeats and none is lost.
     */
    fun loadMore() {
        val current = _state.value
        if (current.loadingMore || !current.hasMore) return
        _state.value = current.copy(loadingMore = true)
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) {
                Db.lawyer(context).search(current.query, limit = PAGE + 1, offset = current.clients.size)
            }
            val more = rows.take(PAGE)
            _state.value = _state.value.copy(
                clients = _state.value.clients + more,
                hasMore = rows.size > PAGE,
                loadingMore = false
            )
        }
    }
}
