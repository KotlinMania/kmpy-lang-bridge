package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PyAsyncWarningsTest {
    @Test
    fun asyncioLoopGatherAndRunWorkAcrossPlatforms() {
        assertFailsWith<PyRuntimeError> {
            PyAsyncio.getRunningLoop()
        }

        val scheduled = mutableListOf<Any?>()
        val loop =
            object : PyEventLoop {
                override fun createTask(awaitable: PyAwaitable<*>) {
                    runSuspendBlocking { scheduled += awaitable.await() }
                }
            }
        PyAsyncio.withEventLoop(loop) {
            PyAsyncio.getRunningLoop().createTask(pyAsync { "scheduled-ok" })
        }
        assertEquals(listOf<Any?>("scheduled-ok"), scheduled)
        assertFailsWith<PyRuntimeError> {
            PyAsyncio.getRunningLoop()
        }

        val gathered =
            runSuspendBlocking {
                PyAsyncio.gather(
                    listOf(
                        pyAsync { "one" },
                        pyAsync<Any?> { throw IllegalStateException("boom") },
                    ),
                    returnExceptions = true,
                )
            }
        assertEquals(2, gathered.size)
        assertEquals("one", gathered[0])
        assertTrue(gathered[1] is IllegalStateException)

        val ran = mutableListOf<String>()
        PyAsyncio.run(
            pyAsync {
                PyAsyncio.sleep(0)
                ran += "done"
            },
        )
        assertEquals(listOf("done"), ran)

        val callable =
            object : PyCallable1 {
                override fun invoke(arg: Any?): Any? = "called:$arg"
            }
        assertTrue(pyIsCallable(callable))
        assertEquals("called:42", pyCall1(callable, 42))
        assertEquals(84, pyCall1({ v: Any? -> (v as Int) * 2 }, 42))
    }

    @Test
    fun warningsRecordFilterAndRestoreState() {
        class CustomPreviewWarning(
            message: String,
        ) : PyFutureWarning(message)

        val outside =
            PyWarnings.catchWarnings(record = true) { w ->
                PyWarnings.simplefilter("always")
                PyWarnings.warn(CustomPreviewWarning("TEST001 preview"))
                assertEquals(1, w.size)
                assertTrue(w[0].warning is PyFutureWarning)
                assertEquals("TEST001 preview", w[0].message)
                PyWarnings.filterwarningsFor<CustomPreviewWarning>("ignore", message = ".*TEST001.*")
                PyWarnings.warn(CustomPreviewWarning("TEST001 suppressed"))
                PyWarnings.warn(CustomPreviewWarning("TEST002 shown"))
                w.size
            }
        assertEquals(2, outside)

        val typeObj = PyTypeObject("PreviewType")
        assertTrue(pyIsType(typeObj))
        assertEquals("PreviewType", pyGetAttr(typeObj, "__qualname__"))
        assertEquals("fallback", pyGetAttr("plain", "__name__", "fallback"))
        val asyncFn =
            object : PyAsyncVarargCallable {
                override suspend fun call(
                    args: List<Any?>,
                    kwargs: Map<String, Any?>,
                ): Any? = args.firstOrNull()
            }
        assertTrue(pyIsCoroutineFunction(asyncFn))
        assertEquals("hi", runSuspendBlocking { asyncFn.call(listOf("hi")) })
    }
}
