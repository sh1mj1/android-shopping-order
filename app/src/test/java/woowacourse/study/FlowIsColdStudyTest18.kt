package woowacourse.study

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class FlowIsColdStudyTest18 {
    @DisplayName("Flow 의 기본 동작 테스트")
    @Test
    fun `Flow 의 기본 동작 테스트`() =
        runTest {
            // given
            val flow =
                flow {
                    emit(1)
                    emit(2)
                    emit(3)
                }

            // when
            val result = flow.toList() // collect flow to list

            // then
            result shouldBe listOf(1, 2, 3)
        }

    @DisplayName("flow builder 는 중단함수가 아니어서 CoroutineScope 가 필요없다")
    @Test
    fun `flow builder is not suspend function, does not need coroutine scope`(): Unit =
        runBlocking {
            // given
            fun usersFlow(): Flow<String> =
                flow {
                    repeat(3) {
                        delay(1000)
                        val ctx = currentCoroutineContext()
                        val name = ctx[CoroutineName]?.name ?: "Unknown"
                        emit("User $it in $name")
                    }
                }

            val emittedValues = mutableListOf<String>()
            val users = usersFlow()

            // when
            withContext(CoroutineName("Name")) {
                val job = launch { users.collect { emittedValues.add(it) } }

                delay(2100)
                job.cancelAndJoin() // job 을 취소하면
            }

            // then
            println("collected values: $emittedValues")
            emittedValues shouldBe listOf("User 0 in Name", "User 1 in Name")
        }

}