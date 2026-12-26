package com.moez.QKSMS.blocking

import io.reactivex.Completable
import io.reactivex.Single
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 保留 BlockingClient 委托入口以兼容旧链路，统一由原生 QksmsBlockingClient 处理
 */
@Singleton
class BlockingManager @Inject constructor(
    private val qksmsBlockingClient: QksmsBlockingClient
) : BlockingClient {

    override fun isAvailable(): Boolean = qksmsBlockingClient.isAvailable()

    override fun getClientCapability(): BlockingClient.Capability = qksmsBlockingClient.getClientCapability()

    override fun shouldBlock(address: String): Single<BlockingClient.Action> = qksmsBlockingClient.shouldBlock(address)

    override fun isBlacklisted(address: String): Single<BlockingClient.Action> = qksmsBlockingClient.isBlacklisted(address)

    override fun block(addresses: List<String>): Completable = qksmsBlockingClient.block(addresses)

    override fun unblock(addresses: List<String>): Completable = qksmsBlockingClient.unblock(addresses)

    override fun openSettings() = qksmsBlockingClient.openSettings()

}
