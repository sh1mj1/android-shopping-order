package woowacourse.study

import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import kotlin.system.measureTimeMillis

class FlowVsSequenceStudyTest19 {
    /**
     * ```
     * fun allUsersSequence(api: UserApi): Sequence<User> = sequence {
     *     var page = 0
     *     do {
     *         val users = api.takePage(page++) // [COMPILE ERROR] 중단 함수이므로 시퀀스의 원소를 소비할 때 블로킹됨.
     *         yieldAll(users)
     *     } while (users.isNotEmpty())
     * }
     * ```
     */

    private fun allUsersFlow(api: UserApi): Flow<User> =
        flow {
            var page = 0
            do {
                val usersFlow = api.takePage(page++)
                emitAll(usersFlow)
            } while (usersFlow.hasElements()) // 빈 페이지가 아닐 때까지 반복
        }

    @DisplayName("Sequence 에서 블로킹이 발생하는 예제")
    @Test
    fun `sequence blocks the main thread due to delay`() =
        runTest {
            // given
            val sequence =
                sequence {
                    repeat(3) {
                        Thread.sleep(1000)
                        yield("User $it")
                    }
                }

            // when
            val result = mutableListOf<String>()
            val time =
                measureTimeMillis {
                    sequence.forEach { result.add(it) }
                }

            // then
            result shouldBe listOf("User 0", "User 1", "User 2")
            println("measure time is $time")
            time shouldBeGreaterThan 3000
        }

    @DisplayName("Flow 에서 비동기 지연을 사용하는 예제")
    @Test
    fun `flow does not block and supports suspend functions like delay`(): Unit =
        runBlocking {
            // given
            val flow =
                flow {
                    repeat(3) {
                        delay(1000)
                        emit("User $it")
                    }
                }

            // when
            val result = mutableListOf<String>()
            val time =
                measureTimeMillis {
                    flow.collect { result.add(it) }
                }

            // then
            result shouldBe listOf("User 0", "User 1", "User 2")
            println("measure time is $time ")
            time shouldBeGreaterThan 3000
        }

    @DisplayName("Sequence와 Flow의 차이 - 블로킹과 비동기 처리 비교")
    @Test
    fun `flow allows concurrent processing while sequence blocks the coroutine`(): Unit =
        runBlocking {
            // given
            // sequence 를 통한 동기적(블로킹) 처리
            val sequenceTIme =
                measureTimeMillis {
                    val sequence =
                        sequence {
                            repeat(3) {
                                Thread.sleep(1000)
                                yield("Sequence User $it")
                            }
                        }
                    // Sequence 가 블로킹 중이므로 아래 작업은 완료 후에 실행됨
                    coroutineScope {
                        launch {
                            repeat(3) {
                                delay(100)
                                println("Processing on coroutine - Sequence")
                            }
                        }
                        sequence.forEach { println(it) }
                    }
                }

            // flow 를 통한 비동기적 처리
            val flowTime =
                measureTimeMillis {
                    val flow =
                        flow {
                            repeat(3) {
                                delay(1000)
                                emit("Flow User $it")
                            }
                        }
                    // Flow를 다른 비동기 작업과 함께 실행
                    coroutineScope {
                        launch {
                            repeat(3) {
                                delay(100)
                                println("Processing on coroutine - Flow")
                            }
                        }
                        flow.collect { println(it) }
                    }
                }

            // then
            println("Flow time: $flowTime ms")
            println("Sequence time: $sequenceTIme ms")

            sequenceTIme shouldBeGreaterThan flowTime
        }

    // 실제 사용 예: 사용자 목록을 가져오는 API
    @DisplayName("사용자 중에서 첫번째 사용자만 받아오는 경우 첫번째 페이지만 로드")
    @Test
    fun `load only first page when get first user`() =
        runTest {
            // given
            val api = UserApi()

            // when
            val result = allUsersFlow(api).first()

            // then
            result shouldBe User("User0")
        }

    @DisplayName("모든 사용자를 받아오는 경우 모든 페이지를 로드")
    @Test
    fun `load all pages when get all users`() =
        runTest {
            // given
            val api = UserApi()

            // when
            val result = allUsersFlow(api).toList()

            // then
            result.size shouldBe 100
        }

    @DisplayName("특정 사용자를 받아오는 경우 특정 사용자가 있는 페이지까지만 페이지를 받아온다.")
    @Test
    fun `load first page - the page that has the user`() =
        runTest {
            // given
            val api = UserApi()
            val targetUser = User("User10")

            // when
            val result = allUsersFlow(api).first { it == targetUser }

            // then
            result shouldBe targetUser
        }

    val api = OfferApi()

    @DisplayName("실제 사용 예: 판매자들이 제공하는 상품 모두 가져오기")
    @Test
    fun `real usecase example - fetch offers from all sellers`() =
        runTest {
            // given
            suspend fun offers(sellers: List<Seller>): List<Offer> =
                coroutineScope {
                    sellers
                        .map { seller ->
                            async { api.requestOffers(seller.id) }
                        }
                        .flatMap { it.await() }
                }

            // when
            val sellers = List(10) { Seller(id = it, name = "seller $it") }

            // then
            offers(sellers).count() shouldBe 30
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun offers(sellers: List<Seller>): List<List<Offer>> =
        sellers
            .asFlow()
            .flatMapMerge(concurrency = 20) { seller ->
                suspend { api.requestOffers(seller.id) }.asFlow()
            }
            .toList()

    // 아래 것도 참고
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun offersEach(sellers: List<Seller>): List<Offer> =
        sellers
            .asFlow()
            .flatMapMerge(concurrency = 20) { seller ->
                api.requestOffers(seller.id).asFlow()
            }
            .toList()

    @DisplayName("실제 사용 예: 판매자들이 제공하는 상품 비동기 가져오기")
    @Test
    fun `real usecase example - fetch offers from all sellers with concurrency`() =
        runTest {
            // given & when
            val sellers = List(10) { Seller(id = it, name = "seller $it") }

            // then
            println(offers(sellers).toList())
        }

}

private suspend fun <T> Flow<T>.hasElements(): Boolean =
    try {
        firstOrNull() != null
    } catch (e: NoSuchElementException) {
        false
    }
