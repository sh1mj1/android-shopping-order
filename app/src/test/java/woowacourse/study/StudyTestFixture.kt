package woowacourse.study

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow


class UserApi {
    private val users = List(100) { User(name = "User$it") }
    private val pageSize = 10

    suspend fun takePage(page: Int): Flow<User> =
        flow {
            val startIndex = page * pageSize
            val endIndex = minOf(startIndex + pageSize, users.size)

            if (startIndex < users.size) {
                users.subList(startIndex, endIndex).forEach { user ->
                    delay(500)
                    emit(user)
                }
            }
        }
}

data class User(val name: String)


data class Seller(val id: Int, val name: String)

data class Offer(val id: Int, val sellerId: Int, val description: String)

class OfferApi {
    suspend fun requestOffers(sellerId: Int): List<Offer> {
        delay(500)
        return listOf(
            Offer(id = 1, sellerId = sellerId, description = "Discount on item A"),
            Offer(id = 2, sellerId = sellerId, description = "Buy one get one free"),
            Offer(id = 3, sellerId = sellerId, description = "Limited time offer on item C"),
        )
    }
}
