package woowacourse.study

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class FlowBuildStudyTest21 {

    @DisplayName("flowOf 로 Flow 생성하기")
    @Test
    fun `create a flow using flowOf`() = runTest {
        val flow = flowOf(1, 2, 3, 4, 5)
        val result = flow.toList()
        result shouldBe listOf(1, 2, 3, 4, 5)
    }

    @DisplayName("Iterable 을 Flow 로 변환하기")
    @Test
    fun `convert Iterable to flow using asFlow`() = runTest {
        val iterable = listOf("A", "B", "C")
        val flow = iterable.asFlow()
        val result = flow.toList()
        result shouldBe listOf("A", "B", "C")
    }

    @DisplayName("Array 를 Flow 로 변환하기")
    @Test
    fun `convert a suspend function to flow`() = runTest {
        val function = suspend {
            delay(1000)
            "UserName"
        }
        val result = function.asFlow().toList()
        result shouldBe listOf("UserName")
    }

    @DisplayName("일반 함수를 Flow 로 변환하기")
    @Test
    fun `convert a regular function to flow`() = runTest {
        suspend fun getUserName(): String {
            delay(1000)
            return "UserName"
        }

        val result = ::getUserName.asFlow().toList()
        result shouldBe listOf("UserName")
    }

    @DisplayName("Flow Builder 를 사용하여 Flow 생성하기")
    @Test
    fun `create a flow using flow builder`() = runTest {
        val flow = flow {
            repeat(3) { num ->
                delay(1000)
                emit(num)
            }
        }
        val result = flow.toList()
        result shouldBe listOf(0, 1, 2)
    }

    @DisplayName("Flow 와 FlowCollector 상호작용 테스트")
    @Test
    fun `test custom flow and FlowCollector interaction`() = runTest {
        val flow = flow {
            emit("A")
            emit("B")
            emit("C")
        }
        val result = mutableListOf<String>()
        flow.collect { value -> result.add(value) }
        result shouldBe listOf("A", "B", "C")
    }



}