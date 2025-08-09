package woowacourse.study

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class SDF {
    @DisplayName("Flow 에서 map 연산자를 사용한 예제")
    @Test
    fun `flow map operator transforms emitted values`() =
        runTest {
            // given
            val flow = flowOf(1, 2, 3).map { it * 2 }

            // when
            val result = flow.toList()

            // then
            result shouldBe listOf(2, 4, 6)
        }

    @DisplayName("Flow 에서 filter 연산자를 사용한 예제")
    @Test
    fun `flow filter operator filters out values`() =
        runTest {
            // given
            val flow =
                flowOf(1, 2, 3, 4)
                    .filter { it % 2 == 0 }

            // when
            val result = flow.toList()

            // then
            result shouldBe listOf(2, 4)
        }

    @DisplayName("Flow 에서 비동기 작업을 처리하는 예제")
    @Test
    fun `flow handles async operations with collect`() =
        runTest {
            // given
            val flow =
                (1..3).asFlow()
                    .map { number ->
                        delay(100) // assume async operation (e.g. network call)
                        number * 2
                    }

            // when
            val result = mutableListOf<Int>()
            flow.collect { value ->
                result.add(value)
            }

            // then
            result shouldBe listOf(2, 4, 6)
        }

    @DisplayName("Flow 에서 예외 처리를 하는 예제")
    @Test
    fun `flow handles exception with catch operator`() =
        runTest {
            // given
            val flow =
                flow {
                    emit(1)
                    emit(2)
                    throw RuntimeException("Error occurred")
                }
                    .catch { e -> emit(-1) } // emit 1 when exception

            // when
            val result = flow.toList()

            // then
            result shouldBe listOf(1, 2, -1)
        }

    @DisplayName("Flow 에서 onCompletion 블록을 사용한 예제")
    @Test
    fun `flow calls onCompletion when flow completes`() =
        runTest {
            // given
            var isCompleted = false
            val flow =
                flowOf(1, 2, 3)
                    .onCompletion { isCompleted = true }

            // when
            flow.collect()

            // then
            isCompleted shouldBe true
        }

}
