package com.example.companion2

import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

// One guide page stored on the phone (a section of the facility's 안내자료).
data class KnowledgeEntry(
    val id: Long = 0L,
    val sourceId: String,
    val title: String,
    val body: String,
    val keywords: String
)

// A page that matched a question, with how much of the question it covered and its score
private data class Scored(val entry: KnowledgeEntry, val coverage: Double, val score: Double)

// Finds the guide pages that answer a question, using only what is stored on the phone.
// Kept free of Android code on purpose: KnowledgeMatcherTest runs it directly on the JVM.
object KnowledgeMatcher {
    // Said word for word when nothing matches: never guess, and offer to hand over to a person
    const val NO_MATCH_INSTRUCTION = "관련 안내 자료가 없습니다. 추측하지 말고 '죄송합니다, 그 내용은 확인 후 안내드리겠습니다. 담당자에게 연결해 드릴까요?'라고만 답하세요."

    const val DEFAULT_LIMIT = 3

    // A route answer comes from several pages (origin, destination and a floor connection), so a
    // route lookup may return more than the usual three
    const val ROUTE_LIMIT = 5

    // At least this share of the question's meaningful words has to be found in a page...
    private const val MIN_COVERAGE = 0.6
    // ...and the match has to be worth something (a single short word like "주차" still counts)
    private const val MIN_SCORE = 2.0

    private val SPACES = Regex("\\s+")
    private val NON_WORD = Regex("[^0-9a-z가-힣ㄱ-ㅎㅏ-ㅣ]+")

    // Question words that are a topic of their own ("위치") only when asked alone: alongside a
    // real topic ("화장실 위치") they must not make the question harder to match
    private val SOFT_TOKENS = setOf("위치")

    // Words that only ask or point, and add nothing to a lookup
    private val STOPWORDS = setOf(
        "어디", "어디에", "어디야", "어디서", "어디쪽", "어디에요", "어디인가요", "어디있어", "어디있어요",
        "어디죠", "어디인지", "어디로", "어느", "어느쪽", "어디쯤",
        "있어", "있어요", "있나요", "있습니까", "있는지", "없어요", "없나요", "있나", "있음",
        "뭐", "뭐야", "뭐예요", "뭐에요", "뭔가요", "무엇", "무슨", "어때", "어떻게", "언제", "몇시",
        "알려줘", "알려줘요", "알려주세요", "주세요", "해줘", "해줘요", "해요", "하나요", "되나요", "돼요",
        "가능", "가능한가", "가능해", "가요", "인가요", "인가", "입니다", "합니다", "이에요", "예요",
        "궁금해요", "궁금한데", "궁금합니다", "문의", "확인", "부탁해요", "부탁드려요", "알고싶어요", "싶어요",
        "혹시", "저기", "여기", "거기", "우리", "그거", "이거", "저거", "그럼", "그리고", "그러면",
        "정도", "경우", "때", "거", "것", "수", "게", "데", "쪽", "쯤", "좀", "네요", "지요", "죠",
        "오르비", "오르비야", "오비", "orbi", "orbit", "orby",
        "안녕", "안녕하세", "안녕하세요", "안녕하십니까", "하이", "헬로", "hello", "hi",
        "사요", "파나요", "대요", "줘"
    )

    // Route words: "정문에서 516호 가는법" only asks how to get somewhere. They are never looked
    // up as topics, and together with "에서" they mark the question as a route lookup
    // (longer forms like "가는법좀" or "가는길에" are caught by the prefix check too)
    private val ROUTE_WORDS = setOf(
        "가는법", "가는길", "가는방법", "가는", "가려면", "가고", "갈래", "갈때", "가야", "가면",
        "이동", "경로", "출발", "도착", "방법", "길찾기", "길안내", "길", "부터",
        "찾아가", "찾아가는", "찾아가기", "걸어가", "걸어가서", "걸어서",
        "거쳐", "거쳐서", "지나", "지나서", "들렀다", "들러",
        "어떻게", "어떻게가", "어떻게가요", "가나", "가나요", "가요"
    )

    // A destination particle right after "에서" ("정문에서 516호로", "…까지", "…쪽", "…에")
    private val DESTINATION_PARTICLES = listOf("까지", "로", "쪽", "에")

    // A floor or room number in a route question: the answer may need the elevator or stairs page
    private val FLOOR_OR_ROOM = Regex("\\d+층|\\d{3,4}호")
    private val CONNECTOR_WORDS = listOf("엘리베이터", "계단")

    // Korean particles and endings that hang off the end of a word ("주차장은", "몇층이에요")
    private val SUFFIXES = listOf(
        "이에요", "이라고", "에서는", "에서도", "으로는", "으로도", "에게서", "습니다", "합니다", "됩니다", "입니다",
        "이지만", "인데요", "에게", "한테", "에서", "으로", "로서", "로써", "까지", "부터", "보다", "처럼", "같이",
        "에는", "에도", "인가요", "이고", "이나", "이란", "이랑", "에요", "예요",
        "이", "가", "은", "는", "을", "를", "에", "의", "도", "만", "과", "와", "랑", "로", "께", "요", "야", "아", "다"
    ).sortedByDescending { it.length }

    // Endings that may leave a one-letter word behind ("쪽이에요" → "쪽"); it is dropped as too short
    private val SHORT_OK_SUFFIXES = setOf("이에요", "에요", "예요", "요", "야", "아", "다", "네요", "지요", "죠")

    // Everyday phrases (with spaces) that mean the same as a guide topic
    private val PHRASES = listOf(
        "차 대는 자리" to "주차",
        "차 대는 데" to "주차",
        "차 대는 곳" to "주차",
        "차 댈 데" to "주차",
        "차댈데" to "주차",
        "주차 자리" to "주차",
        "주차할 곳" to "주차",
        "문 닫는 시간" to "휴무",
        "문닫는 시간" to "휴무",
        "닫는 시간" to "휴무",
        "쉬는 날" to "휴무",
        "문 여는 시간" to "운영시간",
        "문여는 시간" to "운영시간",
        "문 여는시간" to "운영시간",
        "문 열어요" to "운영시간",
        "문 열어" to "운영시간",
        "문 열고" to "운영시간",
        "몇 시까지" to "운영시간",
        "몇시까지" to "운영시간",
        "몇 시에" to "운영시간",
        "몇시에" to "운영시간",
        "언제까지" to "운영시간",
        "무엇을 할 수" to "안내",
        "무엇을 안내" to "안내",
        "뭘 할 수" to "안내",
        "뭐 할 수" to "안내",
        "오시는 길" to "위치",
        "오시는길" to "위치",
        "찾아오는 길" to "위치",
        "찾아오는길" to "위치"
    ).sortedByDescending { it.first.length }

    // Simple synonym and speech-recognition (STT) typo map, word → the guide topic it stands for
    private val SYNONYMS = mapOf(
        // parking
        "주차장" to "주차", "주타장" to "주차", "주타" to "주차", "주차자리" to "주차",
        "파킹" to "주차", "주차권" to "주차", "주차요금" to "주차",
        // floors, restroom, elevator
        "몇층" to "층수", "몆층" to "층수", "층별" to "층수", "층" to "층수",
        "화장싱" to "화장실", "변소" to "화장실", "wc" to "화장실", "토일렛" to "화장실", "레스트룸" to "화장실",
        "엘베" to "엘리베이터", "엘배" to "엘리베이터", "엘레베이터" to "엘리베이터", "엘레베타" to "엘리베이터",
        "엘리베타" to "엘리베이터", "승강기" to "엘리베이터", "리프트" to "엘리베이터",
        // closed days and opening hours
        "휴무일" to "휴무", "휴관" to "휴무", "휴일" to "휴무", "쉬는날" to "휴무",
        "문닫는시간" to "휴무", "닫는시간" to "휴무", "문닫음" to "휴무",
        "영업시간" to "운영시간", "이용시간" to "운영시간", "오픈시간" to "운영시간", "개장시간" to "운영시간",
        "문여는시간" to "운영시간", "여는시간" to "운영시간", "오픈" to "운영시간", "개장" to "운영시간",
        // opening and closing verbs ("몇 시에 닫아요?", "몇 시에 여나요?")
        "닫아" to "운영시간", "닫나" to "운영시간", "닫는지" to "운영시간", "닫을까" to "운영시간",
        "열어" to "운영시간", "여나" to "운영시간", "여는지" to "운영시간", "열까" to "운영시간",
        // what can you do here (the guide's summary page)
        "안내해" to "안내",
        // fees
        "가격" to "요금", "비용" to "요금", "이용료" to "요금", "이용요금" to "요금", "금액" to "요금",
        "얼마" to "요금", "돈" to "요금", "수수료" to "요금", "가격대" to "요금",
        // entrance and location
        "정문" to "입구", "후문" to "입구", "출입구" to "입구", "현관" to "입구", "쪽문" to "입구",
        "주소" to "위치", "장소" to "위치", "소재지" to "위치", "오시는길" to "위치", "찾아오는길" to "위치",
        // booking
        "접수" to "예약", "신청" to "예약", "예약제" to "예약"
    )

    private fun clean(raw: String): String =
        raw.lowercase(Locale.ROOT).replace(NON_WORD, " ").replace(SPACES, " ").trim()

    private fun applyPhrases(cleaned: String): String {
        var text = cleaned
        for ((from, to) in PHRASES) text = text.replace(from, to)
        return text
    }

    private fun stripParticles(token: String): String {
        for (suffix in SUFFIXES) {
            if (token.length > suffix.length && token.endsWith(suffix)) {
                val rest = token.substring(0, token.length - suffix.length)
                if (rest.length >= 2 || suffix in SHORT_OK_SUFFIXES) return rest
            }
        }
        return token
    }

    private fun canonical(token: String): String = SYNONYMS[token] ?: token

    // Words of a piece of text as the matcher compares them (title, body, keywords or question)
    private fun tokensOf(text: String): List<String> =
        applyPhrases(clean(text)).split(' ').filter { it.isNotEmpty() }.map { canonical(stripParticles(it)) }

    // A route word, also when something is still attached to it ("가는법좀", "어떻게가요")
    private fun isRouteWord(token: String): Boolean =
        token in ROUTE_WORDS ||
            ROUTE_WORDS.any { it.length >= 2 && token.length > it.length && token.startsWith(it) }

    private fun isDirectionWord(raw: String): Boolean {
        if (raw in ROUTE_WORDS) return true
        return isRouteWord(canonical(stripParticles(raw)))
    }

    // The question's meaningful words, in order and without repeats. "주타장 있어?" → "주차"
    private fun queryTokens(query: String): List<String> {
        val wanted = LinkedHashSet<String>()
        for (token in tokensOf(query)) {
            if (token.length < 2) continue  // one-letter words ("좀", "뭐") never carry a lookup
            if (token in STOPWORDS || isRouteWord(token)) continue
            wanted.add(token)
        }
        return wanted.toList()
    }

    // "정문에서 516호 가는법" → "정문" to "516호 가는법": a question about getting from one place
    // to another, when both sides name something the guide might have. Any other question is null.
    private fun routeParts(query: String): Pair<String, String>? {
        val cleaned = clean(query)
        val at = cleaned.indexOf("에서")
        if (at <= 0) return null
        val origin = cleaned.substring(0, at).trim()
        val destination = cleaned.substring(at + "에서".length).trim()
        if (origin.isEmpty() || destination.isEmpty()) return null
        val originTokens = queryTokens(origin)
        val destinationTokens = queryTokens(destination)
        // "어디에서 …" or "…에서 뭐 해요" names no two places, so it is no route
        if (originTokens.isEmpty() || destinationTokens.isEmpty()) return null
        val words = destination.split(' ').filter { it.isNotEmpty() }
        val asksHowToGetThere = words.any { isDirectionWord(it) }
        // "정문에서 516호까지": a destination particle is enough when the destination is one word
        val namesDestination = destinationTokens.size == 1 &&
            words.any { word -> DESTINATION_PARTICLES.any { word.endsWith(it) } }
        if (!asksHowToGetThere && !namesDestination) return null
        return origin to destination
    }

    // The normalized question, for logs and tests: "주타장 있어?" → "주차"
    fun normalizeQuery(query: String): String = queryTokens(query).joinToString(" ")

    // The best pages for the question, or none when nothing stored really answers it
    fun search(query: String, entries: List<KnowledgeEntry>, limit: Int = DEFAULT_LIMIT): List<KnowledgeEntry> {
        if (entries.isEmpty()) return emptyList()
        routeParts(query)?.let { (origin, destination) -> return searchRoute(origin, destination, entries) }
        return searchDirect(query, entries, limit)
    }

    // A route ("A에서 B 가는법") is answered from the origin page, the destination page and, when a
    // floor or room number is named, the elevator or stairs page. If the destination itself is not
    // in the guide nothing is returned: the origin page alone must never look like directions to a
    // room the guide does not have.
    private fun searchRoute(origin: String, destination: String, entries: List<KnowledgeEntry>): List<KnowledgeEntry> {
        val destinationMatches = searchDirect(destination, entries, ROUTE_LIMIT)
        if (destinationMatches.isEmpty()) return emptyList()
        val found = LinkedHashSet<KnowledgeEntry>()
        found.addAll(searchDirect(origin, entries, 1))
        val needsConnector = (queryTokens(origin) + queryTokens(destination)).any { FLOOR_OR_ROOM.containsMatchIn(it) }
        // Keep one place free for the connector page before filling the rest with destination pages
        val reservedForConnector = if (needsConnector) 1 else 0
        val roomForDestination = (ROUTE_LIMIT - found.size - reservedForConnector).coerceAtLeast(1)
        found.addAll(destinationMatches.take(roomForDestination))
        if (needsConnector) {
            for (word in CONNECTOR_WORDS) {
                if (found.size >= ROUTE_LIMIT) break
                val connector = searchDirect(word, entries, 1).firstOrNull() ?: continue
                found.add(connector)
            }
        }
        return found.take(ROUTE_LIMIT)
    }

    // One question against the pages, without route splitting
    private fun searchDirect(query: String, entries: List<KnowledgeEntry>, limit: Int): List<KnowledgeEntry> {
        val wanted = queryTokens(query)
        if (wanted.isEmpty()) return emptyList()
        // With a real topic in the question, only those topics have to be covered
        val required = wanted.filter { it !in SOFT_TOKENS }.ifEmpty { wanted }
        val requiredSet = required.toSet()
        val scored = ArrayList<Scored>()
        for (entry in entries) {
            val title = tokensOf(entry.title)
            val keywords = tokensOf(entry.keywords)
            val body = tokensOf(entry.body)
            if (title.isEmpty() && keywords.isEmpty() && body.isEmpty()) continue
            var matchedRequired = 0
            var score = 0.0
            for (word in wanted) {
                // A soft word ("위치" in "화장실 위치") only sets the topic; it doesn't score
                if (word !in requiredSet) continue
                val inTitle = title.any { it.contains(word) }
                val inKeywords = keywords.any { it.contains(word) }
                val inBody = body.any { it.contains(word) }
                if (!inTitle && !inKeywords && !inBody) continue
                matchedRequired++
                // A topic in the page's title counts most, then its keywords, then body mentions
                score += minOf(word.length, 4) + if (inTitle) 2.0 else 0.0 +
                    if (inKeywords) 1.0 else 0.0 + if (inBody) 0.5 else 0.0
            }
            if (matchedRequired == 0) continue
            val coverage = matchedRequired.toDouble() / required.size
            // A question that names something the page doesn't have (e.g. "3층 주차장") is not a match
            if (coverage >= MIN_COVERAGE && score >= MIN_SCORE) scored += Scored(entry, coverage, score)
        }
        return scored.sortedWith(
            compareByDescending<Scored> { it.coverage }
                .thenByDescending { it.score }
                .thenBy { it.entry.id }
        ).take(limit.coerceAtLeast(1)).map { it.entry }
    }

    // The tool's JSON answer. found=false carries the exact words to use instead of guessing.
    fun formatResponse(matches: List<KnowledgeEntry>): String {
        val root = JSONObject()
        if (matches.isEmpty()) {
            root.put("found", false)
            root.put("instruction", NO_MATCH_INSTRUCTION)
        } else {
            val array = JSONArray()
            for (match in matches) {
                array.put(
                    JSONObject()
                        .put("title", match.title)
                        .put("body", match.body)
                        .put("sourceId", match.sourceId)
                )
            }
            root.put("found", true)
            root.put("matches", array)
        }
        return root.toString()
    }
}

// An in-memory set of guide pages, keyed by id. One source (one file or sample page) can hold
// several pages (a file's sections), all sharing the same sourceId. KnowledgeStore keeps this in
// step with its SQLite table, and the JVM tests use it directly (replace, purge, search) without Android.
class KnowledgeIndex {
    private val byId = LinkedHashMap<Long, KnowledgeEntry>()
    private var nextId = 1L

    private fun removeSource(key: String) {
        byId.values.removeAll { it.sourceId == key }
    }

    // A row read back from the database keeps its own id; a new page (id 0) replaces whatever was
    // stored for its sourceId before
    @Synchronized
    fun upsert(entry: KnowledgeEntry) {
        val key = entry.sourceId.trim()
        if (key.isEmpty()) return
        if (entry.id > 0) {
            val stored = entry.copy(sourceId = key)
            byId[stored.id] = stored
            if (stored.id >= nextId) nextId = stored.id + 1
            return
        }
        removeSource(key)
        val id = nextId++
        byId[id] = entry.copy(id = id, sourceId = key)
    }

    // Same sourceId replaces the old page (a page that moved or was edited)
    @Synchronized
    fun replace(sourceId: String, title: String, body: String, keywords: String): KnowledgeEntry {
        val key = sourceId.trim()
        val old = byId.values.firstOrNull { it.sourceId == key }
        val entry = KnowledgeEntry(id = old?.id ?: nextId++, sourceId = key, title = title, body = body, keywords = keywords)
        if (key.isNotEmpty()) {
            removeSource(key)
            byId[entry.id] = entry
        }
        return entry
    }

    // One source's pages all at once: every old page of that source goes, the new ones take its place
    @Synchronized
    fun replaceAll(sourceId: String, pages: List<KnowledgeEntry>) {
        val key = sourceId.trim()
        if (key.isEmpty()) return
        removeSource(key)
        for (page in pages) {
            val id = nextId++
            byId[id] = page.copy(id = id, sourceId = key)
        }
    }

    // The source's pages are gone from the index straight away (deleted or replaced)
    @Synchronized
    fun purgeSource(sourceId: String): Boolean {
        val key = sourceId.trim()
        val before = byId.size
        removeSource(key)
        return byId.size < before
    }

    @Synchronized
    fun purgeAll() {
        byId.clear()
    }

    @Synchronized
    fun entries(): List<KnowledgeEntry> = byId.values.toList()

    @Synchronized
    fun count(): Int = byId.size

    fun search(query: String, limit: Int = KnowledgeMatcher.DEFAULT_LIMIT): List<KnowledgeEntry> =
        KnowledgeMatcher.search(query, entries(), limit)

    fun formatResponse(query: String, limit: Int = KnowledgeMatcher.DEFAULT_LIMIT): String =
        KnowledgeMatcher.formatResponse(search(query, limit))
}

// 100% fictional sample pages for "샘플 안내센터" so the lookup can be tried out safely.
// Never add real facility, education office or personal information here.
val SAMPLE_GUIDE: List<KnowledgeEntry> = listOf(
    KnowledgeEntry(
        sourceId = "sample:overview",
        title = "안내 가능한 내용",
        body = "샘플 안내센터에서 안내해 드리는 내용은 운영시간, 위치 및 입구, 주차 안내, 층별 안내(화장실·엘리베이터), 이용 요금, 휴무일, 예약 안내, 긴급 상황 안내입니다. 이 안내 자료에 없는 질문에는 지어내지 않고 확인 후 안내해 드립니다.",
        keywords = "안내, 안내 가능한 내용, 뭐 할 수 있어, 무엇을 안내, 시설 안내, 샘플 안내센터, 도움말"
    ),
    KnowledgeEntry(
        sourceId = "sample:hours",
        title = "운영시간",
        body = "운영시간은 평일·주말 모두 오전 9시부터 오후 6시까지입니다. 입장 마감은 오후 5시 30분이며, 별도 휴게 시간 없이 상시 운영합니다. 안내데스크도 09:00~18:00에 운영합니다(휴무일 제외).",
        keywords = "운영시간, 운영 시간, 몇 시까지, 언제 문 열어요, 문 여는 시간, 여는 시간, 닫는 시간, 문 닫는 시간, 문닫는시간, 오픈시간, 마감시간, 입장 마감, 9시, 18시"
    ),
    KnowledgeEntry(
        sourceId = "sample:location",
        title = "위치 및 입구",
        body = "샘플 안내센터는 샘플시 샘플구 안내로 100에 있습니다. 정문(입구)은 1층 로비로 이어지며 바로 1층 안내데스크가 있습니다. 동쪽 출입구에는 경사로가 있어 휠체어와 유모차로도 편하게 들어올 수 있습니다.",
        keywords = "위치, 입구, 정문, 오시는 길, 찾아오는 길, 어디, 동쪽 출입구, 경사로, 로비, 주소"
    ),
    KnowledgeEntry(
        sourceId = "sample:parking",
        title = "주차 안내",
        body = "지상 1층 주차장을 운영하며 주차 요금은 무료입니다. 주차 면수는 20면이고 지하 주차장은 없습니다. 만차일 때는 도보 약 5분 거리의 인근 공영주차장을 이용해 주세요.",
        keywords = "주차, 주차장, 차 댈 데, 차 댈 곳, 주차 요금, 무료 주차, 주차 면수, 만차, 공영주차장, 지상 1층 주차장"
    ),
    KnowledgeEntry(
        sourceId = "sample:floors",
        title = "층수 안내",
        body = "건물은 총 3층입니다. 1층에는 안내데스크, 로비, 화장실, 엘리베이터가 있고 2층에는 상담실과 열람실, 3층에는 세미나실이 있습니다. 화장실은 1층 로비 안내데스크 오른쪽에 있고, 엘리베이터는 1층 로비 안내데스크 왼쪽에서 1층~3층 모두 운행합니다.",
        keywords = "층수, 층별 안내, 몇 층, 몇층, 화장실, 엘베, 엘리베이터, 1층, 2층, 3층, 상담실, 열람실, 세미나실"
    ),
    KnowledgeEntry(
        sourceId = "sample:fees",
        title = "이용 요금",
        body = "기본 관람과 시설 이용은 무료입니다. 입장료와 이용료는 없습니다. 일부 체험 프로그램은 사전 안내 후 유료로 운영하며, 프로그램별 요금은 접수할 때 안내해 드립니다.",
        keywords = "요금, 가격, 비용, 입장료, 이용료, 무료, 유료, 체험 프로그램, 얼마"
    ),
    KnowledgeEntry(
        sourceId = "sample:closed",
        title = "휴무일",
        body = "매주 월요일과 법정 공휴일은 휴무입니다. 쉬는 날에는 문을 닫습니다.",
        keywords = "휴무, 휴무일, 쉬는 날, 문 닫는 날, 월요일, 법정 공휴일, 공휴일"
    ),
    KnowledgeEntry(
        sourceId = "sample:booking",
        title = "예약 안내",
        body = "전화 예약 또는 1층 안내데스크 방문으로 접수합니다. 온라인 예약은 지원하지 않습니다. 예약 접수는 안내데스크 운영 시간(09:00~18:00, 휴무일 제외)에 받습니다.",
        keywords = "예약, 접수, 신청, 방문 접수, 전화 예약, 온라인 예약, 단체 예약"
    ),
    KnowledgeEntry(
        sourceId = "sample:emergency",
        title = "긴급 상황 안내",
        body = "화재(불이 났을 때), 응급, 쓰러짐, 다침 같은 긴급 상황이 생기면 다른 안내보다 먼저 즉시 119에 신고하고 1층 안내데스크 담당자를 불러 주세요. 대피가 필요하면 가까운 비상구로 이동한 뒤 119에 연락해 주세요.",
        keywords = "긴급, 긴급 상황, 화재, 불, 불이 났어요, 응급, 쓰러짐, 다침, 119, 신고, 안내데스크 담당자, 비상구"
    )
)
