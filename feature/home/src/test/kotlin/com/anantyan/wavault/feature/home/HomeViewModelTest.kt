package com.anantyan.wavault.feature.home

import android.content.Context
import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.cash.turbine.test
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import com.anantyan.wavault.core.model.ImportState
import com.anantyan.wavault.core.model.ImportWorkKeys
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var filesDir: File
    private lateinit var context: Context
    private lateinit var chatRoomDao: ChatRoomDao
    private lateinit var workManager: WorkManager
    private lateinit var roomsFlow: MutableStateFlow<List<ChatRoomEntity>>
    private lateinit var workInfosFlow: MutableStateFlow<List<WorkInfo>>

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        filesDir = tempFolder.newFolder("app_files")
        context = mockk {
            every { this@mockk.filesDir } returns this@HomeViewModelTest.filesDir
        }
        roomsFlow = MutableStateFlow(emptyList())
        workInfosFlow = MutableStateFlow(emptyList())
        chatRoomDao = mockk(relaxed = true) {
            every { observeAll() } returns roomsFlow
        }
        workManager = mockk {
            every { getWorkInfosByTagFlow(ImportWorkKeys.WORK_TAG) } returns workInfosFlow
            every { pruneWork() } returns mockk(relaxed = true)
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun rooms_computesLocalMediaDirectorySize() = runTest {
        val roomDir = File(filesDir, "chats/7").apply { mkdirs() }
        File(roomDir, "img1.jpg").writeBytes(ByteArray(1536)) // 1.5 KB
        File(roomDir, "img2.jpg").writeBytes(ByteArray(512))  // +0.5 KB = 2.0 KB

        roomsFlow.value = listOf(
            ChatRoomEntity(
                id = 7L,
                title = "Family Group",
                messageCount = 42,
                lastMessagePreview = "See you tonight",
                lastMessageEpoch = 1_735_120_000_000L,
                mediaDirPath = roomDir.absolutePath,
            ),
        )

        val viewModel = HomeViewModel(context, chatRoomDao, workManager)
        viewModel.roomsState.test {
            var state = awaitItem()
            if (!state.isLoaded) state = awaitItem()
            assertTrue(state.isLoaded)
            assertEquals(1, state.items.size)
            assertEquals("Family Group", state.items[0].room.title)
            assertEquals("2,0 KB", state.items[0].formattedSize)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun renameRoom_trimsAndRejectsBlankTitles() = runTest {
        val viewModel = HomeViewModel(context, chatRoomDao, workManager)

        viewModel.renameRoom(10L, "   ")
        advanceUntilIdle()
        coVerify(exactly = 0) { chatRoomDao.rename(any(), any()) }

        viewModel.renameRoom(10L, "  Work Team  ")
        advanceUntilIdle()
        coVerify(timeout = 2_000L, exactly = 1) { chatRoomDao.rename(10L, "Work Team") }
    }

    @Test
    fun deleteRoom_removesDbRowAndDeletesMediaAndFallbackDirectories() = runTest {
        val fallbackDir = File(filesDir, "chats/9").apply { mkdirs() }
        val nestedMediaDir = File(fallbackDir, "WhatsApp Chat").apply { mkdirs() }
        File(nestedMediaDir, "photo.jpg").writeText("jpg")
        coEvery { chatRoomDao.deleteById(9L) } returns Unit

        val viewModel = HomeViewModel(context, chatRoomDao, workManager)
        viewModel.deleteRoom(roomId = 9L, mediaDirPath = nestedMediaDir.absolutePath)

        coVerify(timeout = 2_000L, exactly = 1) { chatRoomDao.deleteById(9L) }
        val deadline = System.currentTimeMillis() + 2_000L
        while (fallbackDir.exists() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10L)
        }
        assertFalse(nestedMediaDir.exists())
        assertFalse(fallbackDir.exists())
    }

    @Test
    fun importProgress_mapsWorkInfoStatesCorrectly() {
        val workId = UUID.randomUUID()
        val runningInfo = mockk<WorkInfo> {
            every { id } returns workId
            every { state } returns WorkInfo.State.RUNNING
            every { progress } returns workDataOf(
                ImportWorkKeys.KEY_STATE to ImportState.PARSING.name,
                ImportWorkKeys.KEY_ROOM_ID to 3L,
                ImportWorkKeys.KEY_SAVED_MESSAGES to 250,
            )
            every { outputData } returns Data.EMPTY
        }
        val failedInfo = mockk<WorkInfo> {
            every { id } returns UUID.randomUUID()
            every { state } returns WorkInfo.State.FAILED
            every { progress } returns Data.EMPTY
            every { outputData } returns workDataOf(
                ImportWorkKeys.KEY_ERROR_MESSAGE to "Zip Slip entry rejected",
            )
        }

        val (_, runningProgress) = HomeViewModel.selectImportProgress(listOf(failedInfo, runningInfo))
        assertEquals(ImportState.PARSING, runningProgress.state)
        assertEquals(250, runningProgress.savedMessages)
        assertEquals(3L, runningProgress.roomId)

        val (_, failedProgress) = HomeViewModel.selectImportProgress(listOf(failedInfo))
        assertEquals(ImportState.FAILED, failedProgress.state)
        assertEquals("Zip Slip entry rejected", failedProgress.errorMessage)

        val (_, dismissedProgress) = HomeViewModel.selectImportProgress(
            workInfos = listOf(failedInfo),
            dismissedIds = setOf(failedInfo.id),
        )
        assertEquals(ImportState.IDLE, dismissedProgress.state)
        assertTrue(HomeViewModel.formatByteSize(0L) == "0 B")
    }

    @Test
    fun importProgress_ignoresPreexistingFinishedWorkAndPrunesOnSessionDismiss() = runTest {
        val oldCompletedWork = mockk<WorkInfo> {
            every { id } returns UUID.randomUUID()
            every { state } returns WorkInfo.State.SUCCEEDED
            every { progress } returns Data.EMPTY
            every { outputData } returns workDataOf(ImportWorkKeys.KEY_SAVED_MESSAGES to 42)
        }
        val oldFailedWork = mockk<WorkInfo> {
            every { id } returns UUID.randomUUID()
            every { state } returns WorkInfo.State.FAILED
            every { progress } returns Data.EMPTY
            every { outputData } returns workDataOf(ImportWorkKeys.KEY_ERROR_MESSAGE to "Old failure")
        }
        workInfosFlow.value = listOf(oldCompletedWork, oldFailedWork)

        val viewModel = HomeViewModel(context, chatRoomDao, workManager)
        viewModel.importProgress.test {
            // Stale finished work on app startup must never resurface banner
            assertEquals(ImportState.IDLE, awaitItem().state)

            val sessionWorkId = UUID.randomUUID()
            val runningSessionWork = mockk<WorkInfo> {
                every { id } returns sessionWorkId
                every { state } returns WorkInfo.State.RUNNING
                every { progress } returns workDataOf(
                    ImportWorkKeys.KEY_STATE to ImportState.PARSING.name,
                    ImportWorkKeys.KEY_SAVED_MESSAGES to 120,
                )
                every { outputData } returns Data.EMPTY
            }
            workInfosFlow.value = listOf(oldCompletedWork, runningSessionWork)
            val parsing = awaitItem()
            assertEquals(ImportState.PARSING, parsing.state)
            assertEquals(120, parsing.savedMessages)

            val completedSessionWork = mockk<WorkInfo> {
                every { id } returns sessionWorkId
                every { state } returns WorkInfo.State.SUCCEEDED
                every { progress } returns Data.EMPTY
                every { outputData } returns workDataOf(ImportWorkKeys.KEY_SAVED_MESSAGES to 120)
            }
            workInfosFlow.value = listOf(oldCompletedWork, completedSessionWork)
            val completed = awaitItem()
            assertEquals(ImportState.COMPLETED, completed.state)
            assertEquals(120, completed.savedMessages)

            viewModel.dismissImportBanner()
            assertEquals(ImportState.IDLE, awaitItem().state)
            verify(exactly = 1) { workManager.pruneWork() }
            cancelAndIgnoreRemainingEvents()
        }
    }
}
