package org.studio.coordinator

import org.studio.commons.types.CommonTypes.Identifier
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

fun runDurableLedgerContractTests() {
    val now = Instant.parse("2026-12-28T06:00:00Z")
    val expiry = now.plusSeconds(120)
    val directory = Files.createTempDirectory("studio-ledger-contract")
    try {
        val replayPath = directory.resolve("replay.log")
        val first = FileReplayGuard(replayPath, Clock.fixed(now, ZoneOffset.UTC))
        val id = Identifier("request", "durable-req-01")
        check(first.claimOnce(id, expiry))
        check(!FileReplayGuard(replayPath, Clock.fixed(now, ZoneOffset.UTC)).claimOnce(id, expiry))

        val concurrencyPath = directory.resolve("concurrent-replay.log")
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(12)
        try {
            val futures = (1..12).map {
                pool.submit<Boolean> {
                    start.await()
                    FileReplayGuard(concurrencyPath, Clock.fixed(now, ZoneOffset.UTC))
                        .claimOnce(Identifier("request", "one-winner"), expiry)
                }
            }
            start.countDown()
            val accepted = futures.count { it.get() }
            check(accepted == 1)
        } finally {
            pool.shutdownNow()
        }

        val tornPath = directory.resolve("torn-replay.log")
        val tornGuard = FileReplayGuard(tornPath, Clock.fixed(now, ZoneOffset.UTC))
        check(tornGuard.claimOnce(Identifier("request", "before-torn-tail"), expiry))
        FileChannel.open(tornPath, StandardOpenOption.WRITE).use { channel ->
            channel.position(channel.size())
            channel.write(ByteBuffer.wrap(byteArrayOf(0x53, 0x41, 0x48)))
            channel.force(true)
        }
        check(FileReplayGuard(tornPath, Clock.fixed(now, ZoneOffset.UTC))
            .claimOnce(Identifier("request", "after-torn-tail"), expiry))

        val reuseAfterExpiry = FileReplayGuard(replayPath, Clock.fixed(now.plusSeconds(121), ZoneOffset.UTC))
        check(reuseAfterExpiry.claimOnce(id, now.plusSeconds(300)))

        val corruptPath = directory.resolve("corrupt-replay.log")
        check(FileReplayGuard(corruptPath, Clock.fixed(now, ZoneOffset.UTC))
            .claimOnce(Identifier("request", "corrupt-me"), expiry))
        FileChannel.open(corruptPath, StandardOpenOption.READ, StandardOpenOption.WRITE).use { channel ->
            val last = ByteBuffer.allocate(1)
            channel.read(last, channel.size() - 1)
            last.flip()
            val value = last.get()
            channel.write(ByteBuffer.wrap(byteArrayOf((value.toInt() xor 0x01).toByte())), channel.size() - 1)
            channel.force(true)
        }
        val corruptRejected = runCatching {
            FileReplayGuard(corruptPath, Clock.fixed(now, ZoneOffset.UTC))
                .claimOnce(Identifier("request", "must-fail-closed"), expiry)
        }
        check(corruptRejected.isFailure)

        val auditPath = directory.resolve("audit.log")
        val audit = FileAuditSink(auditPath)
        val event = AuditEvent(
            "durable-req-01", "lookup-record", "controlled-external-v1",
            "policy:1.0.0", "STARTED", "AUTHORIZED", now
        )
        check(audit.append(event))
        check(audit.append(event.copy(phase = "DENIED", outcome = "DENIED_AUTHORIZATION")))
        check(audit.append(event.copy(phase = "DENIED", outcome = "DENIED_CAPABILITY")))
        check(Files.size(auditPath) > 0)
        check(!audit.append(event.copy(requestId = "contains secret")))

        println("durable ledger contract tests: PASS")
    } finally {
        directory.toFile().deleteRecursively()
    }
}
