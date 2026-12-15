package com.heaton.funnyvote.data.repository

import com.heaton.funnyvote.data.local.dao.UserDao
import com.heaton.funnyvote.data.local.entity.UserEntity
import kotlinx.coroutines.flow.Flow

// [教學註解] 純 Kotlin 類別，透過 Koin RepositoryModule 的 singleOf(::UserRepository) 注入。
class UserRepository(
    private val userDao: UserDao
) {
    fun getUser(): Flow<UserEntity?> {
        return userDao.getUser()
    }

    suspend fun saveUser(user: UserEntity) {
        userDao.insertUser(user)
    }
}
