package com.nx.android.data.recomp

import com.nx.android.domain.recomp.RecompBuild
import com.nx.android.domain.recomp.RecompState
import javax.inject.Inject
import javax.inject.Singleton

/** One engine's builds as the pages show them, whichever engine it is: its queue, and what can be done about a build in it. */
interface BuildQueue {
    /** First to last. */
    val builds: List<RecompBuild>

    /** Why nothing goes on right now, in the engine's words ("" when nothing holds the queue). */
    val waitsFor: String

    /** A stopped build again. */
    fun again(build: RecompBuild)

    /** Stops the build that runs, takes a waiting one out of the queue, or a stopped one's card away. */
    fun cancel(build: RecompBuild)
}

val BuildQueue.running: RecompBuild? get() = builds.firstOrNull { it.state == RecompState.RUNNING }

/** Every engine's queue. They build side by side: one engine's builds do not wait for another's. */
@Singleton
class BuildQueues @Inject constructor(val switch: RecompBuilds, val switch2: Swap2Builds, val n3ds: PocketBuilds) {
    val all: List<BuildQueue> = listOf(switch, switch2, n3ds)

    val running: RecompBuild? get() = all.firstNotNullOfOrNull { it.running }
}
