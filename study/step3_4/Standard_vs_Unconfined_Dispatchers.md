# StandardTestDispatcher vs UnconfinedTestDispatcher

코틀린 코루틴 테스트 라이브러리에는 코루틴 기반 코드를 테스트하는 여러 툴이 있다.  
StandardTestDispatcher 와 UnconfinedTestDispathcer 가 주요 디스패처이다.  
각자 특별한 특성과 사용 사례가 있어 효과적이고 잘 제어된 코루틴 테스트를 만들 수 있다.

## `StandardTestDispatcher`

StandardTestDispatcher 는 코루틴을 큐에 넣고 명시적으로 실행을 제어하는 테스트 디스패처이다.  
이 디스패처는 타이밍과 코루틴 실행의 순서를 정확하게 제어할 수 있다.  
특히 정확한 스케줄링이 필요한 복잡한 비동기 시나리오에 유용하다.

### 특징
- **큐잉 동작**: StandardTestDispatcher 로 시작된 코루틴은 큐에 넣어지고 테스트가 가상 시계를 명시적으로 전진시키거나 실행할 때까지 실행되지 않는다.
- **가상 시간 제어**: 실제 대기 없이 시간 종속 코드를 테스트할 때 사용하는 가상 시계를 제공한다.  이는 
이는 실제 대기 없이 시간 종속 코드를 테스트할 때 중요하다.  
- **결정론적 실행**: 코루틴 실행을 제어할 수 있어 테스트를 결정론적이고 재현 가능하게 만든다.  

### 주요 메소드
- **`advanceTimeBy`**: 지정된 기간만큼 가상 시계를 전진시켜 그 기간 동안 예약된 모든 코루틴을 실행한다.
- **`advanceUntilIdle`**: 예약된 작업이 없을 때까지 모든 코루틴을 실행한다.
- **`runCurrent`**: 가상 시계를 전진시키지 않고 즉시 실행해야 하는 모든 코루틴을 실행한다.

### Use Cases
- **복잡한 코루틴 스케줄링**: 의존성이나 지연이 있는 여러 코루틴이 있고 명시적으로 실행 순서를 제어해야 할 때 유용하다.
- **시간 기반 로직 테스트**: 지연, 타이머 또는 다른 시간 종속 작업에 의존하는 코드를 테스트할 때 유용하다.
- **완전한 실행 보장**: 모든 예약된 코루틴이 완료될 때까지 기다려야 할 때 유용하다.

### Example

```kotlin
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class MyCoroutineTest {

    @Test
    fun testWithStandardTestDispatcher() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)

        // Use dispatcher in your test
        mySuspendFunction(dispatcher)

        // Move the virtual clock to run all enqueued coroutines
        advanceUntilIdle()

        // Assertions after all coroutines have completed
        // ...
    }

    suspend fun mySuspendFunction(dispatcher: StandardTestDispatcher) {
        // Use dispatcher for testing coroutine scheduling
        // ...
    }
}
```

## `UnconfinedTestDispatcher`
`UnconfinedTestDispatcher` 는 코루틴을 시작하자마자 큐잉없이 즉시 실행하는 더 간단한 테스트 디스패처이다.  
이 디스패처는 코루틴 실행을 지연시키거나 제어하지 않고 즉시 실행한다.

### 특징
- **즉시 실행**: `UnconfinedTestDispatcher` 로 시작된 코루틴은 호출 스레드에서 즉시 실행되어, `Dispatchers.Unconfined` 와 유사하게 동작한다.
- **큐잉 없음**: `StandardTestDispatcher` 와 달리 코루틴을 큐에 넣지 않거나 수동으로 전진시킬 필요가 없다.
- **오버헤드 감소**: 큐나 가상 시계를 관리하지 않아 오버헤드가 낮고 간단한 테스트에 적합하다.

### 주요 메소드
- **직접 실행 없음!**: 코루틴을 직접 실행하거나 제어할 수 있는 특별한 메소드는 없다.
- **간단한 Time-Free 테스트**: 코루틴의 정확한 스케줄링이 필요하지 않고 즉시 실행이 충분한 경우 유용하다. 
non-blocking 이고 동기화된 방식처럼 즉시 실행하고 싶을 때!

### Use Cases
- **간단한 코루틴 테스트**: 정확한 스케줄링이나 지연 처리가 중요하지 않은 테스트에 적합하다.
- **동기식 테스트**: 비동기 코루틴 코드를 동기식 실행 스타일로 변환해 테스트할 때 유용하다. 테스트를 작성하기 쉽고 간단하게 만든다.
- **시간 조작 없는 빠른 테스트**: 가상 시간이나 코루틴 순서 조작이 필요 없는 빠른 테스트에 적합하다.

### Example

```kotlin
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class MyCoroutineTest {

    @Test
    fun testWithUnconfinedTestDispatcher() = runTest {
        val dispatcher = UnconfinedTestDispatcher()

        // Use dispatcher in your test
        mySuspendFunction(dispatcher)

        // Assertions immediately after function call since coroutines run instantly
        // ...
    }

    suspend fun mySuspendFunction(dispatcher: UnconfinedTestDispatcher) {
        // Use dispatcher for direct execution of coroutines
        // ...
    }
}
```

## 언제 어떤걸 써야 하나?
### `StandardTestDispatcher`
- **복잡한 타이밍 시나리오**: 정확한 타이밍, 지연 또는 복잡한 스케줄링이 필요한 코드를 테스트할 때 사용한다.
- **제어된 실행**: 특정 시점에서 코루틴이 실행되는 상태를 확인해야 할 때 사용한다. 
특정 시점에서의 상태를 확인해야 할 때 사용한다.
- **결정론적 테스트**: 다중 또는 중첩된 코루틴을 포함하는 테스트에서 결정론적 동작을 보장할 때 사용한다.

### `UnconfinedTestDispatcher`
- **간단한 테스트**: 코루틴 테스트가 간단하고 별도 스케줄링 없이 실행을 즉시 원할 때 사용한다.
- **동기식 동작**: 동기식 실행을 원할 때 유용하다. 시간이나 코루틴 순서를 신경 쓰지 않고 즉시 실행하고 싶을 때 사용한다.
- **빠르고 쉬움**: 세밀한 코루틴 실행 제어가 필요 없는 테스트를 빠르고 쉽게 설정하고 실행할 때 사용한다.

두 디스패처 모두 테스트할 때 사용되는 곳이 있다.  
작성한 코루틴 코드의 복잡성과 특정 테스팅 요구사항에 맞춰서 선택하면 된다.  

그래서 언제 사용해야 하는데??!!  
잘 모르겠다.... 😢

일단 이 부분은 백로그로 남겨두고, 나중에 코루틴과 더 간간한 usecase 에서의 테스트 디스패처 사용법을 학습 테스트하면서 익히고 다시 와보자.. 
