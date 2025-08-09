# 플로우란 무엇인가요? 코틀린 코루틴 19장

Flow 는 비동기적으로 계산해야 할 값의 스트림이다.
인터페이스

```kotlin
interface Flow<out T> {
    suspend fun collect(collector: FlowCollector<T>)
}
```

Flow 를 구독(subscribe)하거나 수집(collect)하는 구간에서 Flow 로부터 방출되는 값을 하나씩 처리한다.
이 때 Flow가 끝날 때까지 값들을 처리하며, 데이터 스트림의 끝에 도달하면 Flow가 종료됩니다.
Flow 를 처리하는 다른 함수들은 확장 함수로 정의되어 있다.

## Flow vs Sequence

시퀀스 빌더 내부에 중단점이 있다면 값을 기다리는 스레드가 블로킹된다.

따라서 sequence 빌더의 스코프에서는 SequenceScope 의 리시버에서 호출되는 함수(yield 와 yieldAll) 외에 다른 중단 함수를 사용할 수 없다.

```kotlin
fun getSequence(): Sequence<String> = sequence {
    repeat(3) {
//            delay(100)  // [COMPILE ERROR]
        yield("User $it")
    }
}
```

시퀀스를 잘못 사용하면 안되기 때문에 중단 함수를 사용할 수 없다는 제약 사항이 도입된 것이다.

누군가 HTTP 의 엔드 포인트로부터 시퀀스를 사용해 페이징 기법으로 빈 페이지를 받을 때까지 모든 사용자의 리스트를 얻는 경우를 생각해보자.
Sequence 는 iterator 가 중단 함수가 아니기 때문에, 시퀀스의 원소를 소비할 때 블로킹이 되는 것이 문제가 된다.

```kotlin
fun allUsersSequence(api: UserApi): Sequence<User> = sequence {
    var page = 0
    do {
        val users = api.takePage(page++) // 중단 함수이므로 컴파일 에러가 발생
        yieldAll(users)
    } while (!users.isNullOrEmpty())
}
```

시퀀스는 위와 같은 상황에서 사용할 수 없다.

아래에서도 Sequence 를 사용했기 때문에 forEach 에서 블로킹이 발생한다.

```kotlin
fun fooSequence(): Sequence<String> = sequence {
    repeat(3) {
        Thread.sleep(1000) // 블로킹 함수 사용
        // 여기에 delay(1000) 이 있는 것과 같은 결과
        yield("User $it")
    }
}

suspend fun main() {
    withContext(newSingleThreadContext("main")) {
        launch {
            repeat(3) {
                delay(100)
                println("Processing on coroutine")
            }
        }
        val list = fooSequence()
        list.forEach { println(it) }
    }
}
```

```
(1초 후) <- 블로킹
User0
(1초 후) <- 블로킹
User1
(1초 후) <- 블로킹
User2
Processing on coroutine
(0.1초 후)
Processing on coroutine
(0.1초 후)
Processing on coroutine
```

이런 상황에서 Sequence 대신 Flow 를 사용해야 한다.
flow 빌더와 연산은 중단 함수이며 구조화된 동시성과 적절한 예외 처리를 지원한다.

위 예시를 Flow 를 사용해서 처리한다면

```kotlin
fun fooFlow(): Flow<String> = flow {
    repeat(3) {
        delay(1000)
        emit("User $it")
    }
}

suspend fun main() {
    withContext(newSingleThreadContext("main")) {
        launch {
            repeat(3) {
                delay(100)
                println("Processing on coroutine")
            }
        }
        val list = fooFlow()
        list.collect { println(it) }
    }
}
```

```
(0.1초 후) <- getFlow 에서 블로킹이 되지 않았다.
Processing on coroutine
(0.1초 후)
Processing on coroutine
(0.1초 후)
Processing on coroutine
(0.7 초 후: 1 - 0.1 * 3)
User0
(1초 후)
User1
(1초 후)
User2
```

플로우 함수를 호출함으로써 다음 페이지가 나오자마자 처리할 수 있으며, 얼마나 많은 페이지를 얻어와야 하는지 정할 수 있다.
즉, 아래처럼 사용할 수 있다.
`allUsersFlow(api).first()` 를 호출하면 첫번째 페이지만 받아온다.
`allUsersFlow(api).toList()` 를 호출하면 모든 페이지를 받아온다.
`allUsersFlow(api).find { it.id == id }` 를 호출하면 id 값을 가진 사용자를 찾을 때까지 페이지를 받아온다.

```kotlin
fun allUsersFlow(api: UserApi): Flow<User> = flow {
    var page = 0
    do {
        val users = api.takePage(page++)
        emitAll(users)
    } while (!users.isNullOrEmpty())
}
```

## 플로우의 특징 코틀린

플로우의 최종 연산은 스레드를 블로킹하는 대신 코루틴을 중단시킨다.
플로우는 코루틴 컨텍스트를 활용하고 예외를 처리하는 등의 코루틴 기능도 제공한다.
플로우 처리는 취소 가능하며, 구조화된 동시성을 기본적으로 갖추고 있다.

flow 빌더는 중단 함수가 아니다.
어떠한 스코프도 필요없다.
플로우의 최종 연산은 중단 가능하다.
연산이 실행될 때 부모 코루틴과의 관계가 정립된다.

```kotlin
// flow builder 는 중단함수가 아니어서 CoroutineScope 가 필요없다.
fun usersFlow(): Flow<String> = flow {
        repeat(3) {
            delay(1000)
            val ctx = currentCoroutineContext()
            val name = ctx[CoroutineName]?.name
            emit("User $it in $name")
        }
    }

suspend fun main() {
    val users = usersFlow()

    withContext(CoroutineName("Name")) {
        val job = launch {
            // collect 는 중단 함수.
            users.collect { println(it) }
        }
        launch {
            delay(2100)
            println("I got enough")
            job.cancel()
        }
    }
}
```

```
(1초 후)
User 0 in Name
(1초 후)
User 1 in Name
(1초 후)
User 2 in Name
(0.1초 후)
I got enough
```

## 실제 사용 예

판매자 목록을 가지고 잇다고 하자.
판매자들이 제공하는 상품을 가져와야 한다.
컬렉션 처리 내부에서 async 를 사용하면 동시 처리를 할 수 잇다.

```kotlin
suspend fun getOffers(sellers: List<Seller>): List<Offer> = coroutineScope {
    sellers
        .map { seller ->
            async { api.requestOffers(seller.id) }
        }
        .flatMap { it.await() }
}
```

위와 같은 접근 방식도 괜찮지만, 판매자들이 많을 때 한 번에 요청을 보내면 우리 서비스 뿐 아니라 요청을 받을 서버 둘 모두에게 좋지 않다.
이 경우 동시성 호출의 수를 20 으로 제한하기 위해 동시성 속성이 20으로 제한된 flatMapMerge 를 사용할 수 잇다.

```kotlin
suspend fun offers2(sellers: List<Seller>): List<List<Offer>> = sellers
    .asFlow()
    .flatMapMerge(concurrency = 20) { seller ->
        suspend { api.requestOffers(seller.id) }.asFlow() // Flow<List<Offer>> 생성
    }
    .toList() // Flow<List<Offer>>를 List<List<Offer>>로 수집

```

```
sellers (List<Seller>)
|
| asFlow()  - 각 Seller를 비동기로 처리
        v
flatMapMerge(concurrency = 20) -- 각 Seller마다 `requestOffers` 호출
|
| suspend { api.requestOffers(seller.id) } -> List<Offer>
| asFlow()                                 -> Flow<List<Offer>> (List 전체 방출)
v
collect
|
| 각 Seller의 Offer 리스트가 개별 List<Offer>로 모여 최종적으로 List<List<Offer>>로 수집
v
List<List<Offer>>
```

참고로

```kotlin
suspend fun offers(sellers: List<Seller>): List<Offer> = sellers
    .asFlow()
    .flatMapMerge(concurrency = 20) { seller ->
        api.requestOffers(seller.id).asFlow()
    }
    .toList()
```

```
sellers (List<Seller>)
    |
    | asFlow()  - 각 Seller를 비동기로 처리
    v
flatMapMerge(concurrency = 20) -- 각 Seller마다 `requestOffers` 호출
    |
    | api.requestOffers(seller.id) -> List<Offer>
    | asFlow()                     -> Flow<Offer> (각 Offer 개별 방출)
    v
collect
    |
    | 개별 Offer가 최종적으로 하나의 List<Offer>로 평탄화되어 수집
    v
List<Offer>

```

예시: 2000명의 판매자가 있을 때:
너무 많은 요청을 한번에 보내면 우리 서비스 뿐 아니라 서버에게도 좋지 않다.
첫 번째 20명의 판매자에 대한 상품 정보를 요청하고 완료되면 그 다음 20명의 판매자 요청을 보냅니다.
이렇게 동시에 최대 20개의 요청을 처리하며, 이 작업을 2000명에 대해 반복합니다.
마지막으로, 2000명의 판매자에 대한 상품 결과를 모두 합친 리스트를 반환합니다.

## 요약

플로우는 시퀀스와 달리 코루틴을 지원한다.
플로우는 비동기적으로 계산되는 값을 나타낸다.

# 플로우 만들기 코루틴 21장

* 원시값을 가진 flow
  `flowOf(1, 2, 3, 4, 5)`
* 컨버터
  Iterable, Iterator, Sequence 를 `asFlow()`


* 함수를 플로우로 바꾸기   
  플로우는 시간상 지연되는 하나의 값을 나타낼 때 자주 사용된다.
  중단 함수를 플로우로 변환하는 것 또한 가능하다.
  이 때 중단 함수의 결과가 플로우의 유일한 값이 된다.
  중단 함수를 플로우로 바꾸려면 `(suspend() -> T)` 와 `() -> T` 같은 함수형의 확장 함수인 `asFlow()`사용하자.

```kotlin
suspend fun main() {
    val function = suspend { // 중단 함수를 람다식으로 만든 것.
        delay(1000)
        "UserName"
    }

    function.asFlow()
        .collect { println(it) }
}
```

```
(1초 후)
UserName
```

일반 함수를 변경하려면

```kotlin
suspend fun getUserName(): String {
    delay(1000)
    return "UserName"
}
suspend fun main() {
    ::getUserName
        .asFlow()
        .collect { println(it) }
}
```

## 플로우 빌더

flow 빌더는 시퀀스를 만드는 sequence 빌더나 채널을 만드는 produce 빌더와 비슷하게 작동한다.
빌더는 flow 함수를 먼저 호출하고 람다식 내부에서 emit 함수를 사용해 다음 값을 방출한다.
Channel 이나 flow 에서 모든 값을 방출하려면 emitAll 을 사용할 수 있다.

```kotlin
emitAll(flow)
// ====
flow.collect { emit(it) }
```

```kotlin
fun makeFlow(): Flow<Int> = flow {
    repeat(3) { num ->
        delay(1000)
        emit(num)
    }
}

suspend fun main() {
    makeFlow()
        .collect { println(it) }
}
```

```
(1초 후)
0
(1초 후)
1
(1초 후)
2
```

## 플로우 빌더 이해하기

```kotlin
fun <T> flow(
    block: suspend FlowCollector<T>.() -> Unit
): Flow<T> = object : Flow<T>() {
    override suspend fun collect(collector: FlowCollector<T>) {
        collector.block()
    }
}

interface Flow<out T> {
    suspend fun collect(collector: FlowCollector<T>)
}

fun interface FlowCollector<in T> {
    suspend fun emit(value: T)
}
```

```kotlin
fun main() = runBlocking[
    flow { // 1  block: suspend FlowCollector<T>.() -> Unit
        emit("A")
        emit("B")
        emit("C")
    }.collect { value ->
        println(value) // 2 리시버
    }
]
```

```
A
B
C
```

collect 를 호출하면 1에서 정의된 람다식을 실행하기 시작하고
emit 을 호출햇을 때 2 에서 정의된 람다식을 호출한다.

## 채널 플로우(channelFlow)

채널 플로우 빌더는 일반함수이며 collect 와 같은 최종 연산으로 시작된다.
한 번 시작하기만 하면 리시버를 기다릴 필요 없이 분리된 코루틴에서 값을 생성한다는 점이 채널과 비슷하다.
따라서 다음 페이지를 얻어오는 동시에 사용자를 확인할 수 잇다

```kotlin
class FakeUserApi {
    private val users = List(20) { User("User$it") }
    private val pageSize: Int = 3

    override suspend fun takePage(page: Int): List<User>? {
        delay(1000)
        return users
            .drop(page * pageSize)
            .take(pageSize)
    }
}

fun allUsersFlow(api: UserApi): Flow<User> = channelFlow {
    var page = 0
    do {
        println("Fetching page $page")
        val users = api.takePage(page++)
        users?.forEach { send(it) }
    } while (!users.isNullOrEmpty())
}
suspend fun main() {
    val api = FakeUserApi()
    val users = allUsersFlow(api)
    val user = users
        .first {
            println("Checking $it")
            delay(1000)
            it.name == "User3"
        }
    println(user)
}
```

```
Fetching page 0
(1초 후)
Checking User0
Fetching page 1
(1초 후)
Checking User1
Fetching page 2
(1초 후)
Checking User2
Fetching page 3
(1초 후)
Checking User3
Fetching page 4
(1초 후)
User(name=User3)
```

## 콜백플로우

# 플로우 생명주기 함수 코루틴 22장

## onEach

flow 의 값을 하나씩 받는다

```kotlin
fun main() = runBlocking {
    flowOf(1, 2, 3, 4)
        .onEach { print(it) }
        .collect() // 1234
}
```

```kotlin
suspend fun main() {
    flowOf(1, 2, 3, 4)
        .onEach { delay(1000) }
        .collect { print(it) }
}
```

```
(1초 후)
1
(1초 후)
2
```

## onStart

최종 연산이 시작될 때와 같이 플로우가 시작될 때 호출되는 리스너를 설정한다.
첫번째 원소가 생성되는 것을 기다렷다가 호출되는 게 아니다.
첫번째 원소를 요청햇을 때 호출되는 함수이다.

```kotlin
suspend fun main() {
    flowOf(1, 2, 3, 4)
        .onEach { delay(1000) }
        .onStart { println("Before") }
        .collect { print(it) }
}
```

```
Before
(1초 후)
1
(1초 후)
2
```

onStart 에서도 원소를 방출할 수 잇다.

```kotlin
import java.util.concurrent.Flow

suspend fun main() {
    flowOf(1, 2, 3, 4)
        .onEach { delay(1000) }
        .onStart { emit(0) }
        .collect { print(it) }
}
```

```
0
(1초 후)
1
(1초 후)
2
```

## onCompletion

플로우가 완료되었을 때 호출되는 리스너를 추가한다

```kotlin
suspend fun main() = coroutineScope {
    flowOf(1, 2)
        .onEach { delay(1000) }
        .onCompletion { println("Completed") }
        .collect { print(it) }
}
```

```
(1초 후)
1
(1초 후)
2
Done
```

안드로이드에서는 네트워크 응답을 기다리고 잇는 척도인 프로그레스 바를 보여주기 위해 onStart 를 사용하며
가리기 위해서는 onCompletion 을 사용한다.

```kotlin
fun updateNews() {
    scope.launch {
        newsFlow()
            .onStart { showProgress() }
            .onCompletion { hideProgress() }
            .collect { view.showNews(it) }
    }
}
```

## onEmpty

원소를 내보내기 전에 플로우가 완료되면 실행된다

```kotlin
suspend fun main() = coroutineScope {
    flow<List<Int>> { delay(1000) }
        .onEmpty { emit(emptyList()) }
        .collect { println(it) }
}
```

```
(1초 후)
[]
```

## catch

플로우를 만들거나 처리하는 도중에 예외가 발생한다면, 예외를 잡고 관리할 수 잇다.
리스너는 예외를 인자로 받고 정리를 위한 연산을 수행한다

```kotlin
class MyError : Throwable("MyError")

val flow = flow {
    emit(1)
    emit(2)
    throw MyError()
}

suspend fun main(): Unit {
    flow.onEach { println(it) }
        .catch { e -> println("Caught $e") }
        .collect { println("Collected $it") }
}
```

```
Got 1
Collected 1
Got 2
Collected 2
Caught MyError
```

위 예제에서 onEach 는 예외에 반응하지 않는다.
map, filter 와 같은 연산자도 마찬가지이다.
오직 onCompletion 핸들러만 예외가 발생햇을 때 호출된다

블라 블라...

## 잡히지 않은 예외

블라 블라..

## flowOn

(onEach, onStart, onCompletion 같은) 플로우 연산과
(flow 나 channelFlow 와 같은) 플로우 빌더의 인자로 사용되는 람다식은 모두 중단함수이다.

중단함수는 컨텍스트가 필요하다.
구조화된 동시성을 위해 부모와 관계를 유지한다.
플로우의 함수들이 어디서 컨텍스트를 얻어올까?
collect 가 호출되는 곳의 컨텍스트이다.

```kotlin
fun usersFlow(): Flow<String> = flow {
    repeat(2) {
        val ctx = currentCoroutineContext()
        val name = ctx[CoroutineName]?.name
        emit("User$it in $name")
    }
}

suspend fun main() {
    val users = usersFlow()
    withContext(CoroutineName("Name1")) {
        users.collect { println(it) }
    }

    withContext(CoroutineName("Name2")) {
        users.collect { println(it) }
    }
}
```

```
User0 in Name1
User1 in Name1
User0 in Name2
User1 in Name2
```

최종 연산을 호출하면 상위에 잇는 모든 원소를 요청하면서 코루틴 컨텍스트를 전달한다.

이 때 flowOn 함수로 컨텍스트를 변경할 수도 잇다.

```kotlin
suspend fun present(place: String, message: String) {
    val ctx = currentCoroutineContext()
    val name = ctx[CoroutineName]?.name
    println("[$name] $message on $place")
}

fun messageFlow(): Flow<String> = flow {
    present("flow builder", "Message")
    emit("Message")
}

suspend fun main() {
    val users = messagesFlow()
    withContext(CoroutineName("Name1")) {
        users
            .flowOn(CoroutineName("Name3"))
            .onEach { present("onEach", it) }
            .flowOn(CoroutineName("Name2"))
            .collect { present("collect", it) }
    }
}

```

```
[Name3] Message on flow builder
[Name2] Message on onEach
[Name1] Message on collect
```

flowOn 은 플로우에서 윗부분에 있는 함수에서만 작동한다.

## launchIn

collect 는 플로우가 완료될 때까지 코루틴을 중단하는 중단 연산이다.
launch 빌더로 collect 를 래핑하면 플로우를 다른 코루틴에서 처리할 수 있다.
플로우의 확장 함수인 launchIn 을 사용하면 유일한 인자로 스코프를 받아 collect 를 새로운 코루틴에서 시작할 수 있다.

```kotlin
fun <T> Flow<T>.launchIn(scope: CoroutineScope): Job = scope.launch { collect() }
```

별도의 코루틴에서 플로우를 시작하기 위해 launchIn 을 주로 사용한다.

```kotlin
suspend fun main(): Unit = coroutineScope {
    flowOf("User1", "User2")
        .onStart { println("User:") }
        .onEach { println(it) }
        .launchIn(this)
}
```

```
Users:
User1
User2
```

