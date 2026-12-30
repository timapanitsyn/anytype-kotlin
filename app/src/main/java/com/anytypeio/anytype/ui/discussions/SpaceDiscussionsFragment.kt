package com.anytypeio.anytype.ui.discussions

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.fragment.compose.content
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.navigation.fragment.findNavController
import com.anytypeio.anytype.R
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.ObjectType
import com.anytypeio.anytype.core_models.primitives.SpaceId
import com.anytypeio.anytype.core_utils.ext.arg
import com.anytypeio.anytype.core_utils.ext.toast
import com.anytypeio.anytype.di.common.componentManager
import com.anytypeio.anytype.ui.chats.ChatFragment
import com.anytypeio.anytype.ui.editor.EditorFragment
import com.anytypeio.anytype.ui.sets.ObjectSetFragment
import com.anytypeio.anytype.ui.settings.typography
import timber.log.Timber

class SpaceDiscussionsFragment : Fragment() {
    private val space: Id get() = arg(SPACE_KEY)
    private val vm by viewModels<SpaceDiscussionsViewModel> {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SpaceDiscussionsViewModel(requireContext(), SpaceId(space), componentManager().spaceDiscussionsDependencies()) as T
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Refresh even for chats with no active native message subscription.
                while (true) {
                    delay(30_000)
                    vm.refresh(background = true)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refresh()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val activity = requireActivity()
        return content {
            CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides activity) {
                MaterialTheme(typography = typography) {
                    SpaceDiscussionsScreen(vm, onBack = { findNavController().popBackStack() }, onSource = ::openSource,
                        onMessage = ::openMessage)
                }
            }
        }
    }

    private fun openSource(entry: DiscussionsEntry) {
        runCatching {
            val source = entry.source
            val nav = findNavController()
            if (!source.discussion) {
                nav.navigate(R.id.chatScreen, ChatFragment.args(space = space, ctx = source.chat, popUpToVault = false))
            } else if (source.owner.layout == ObjectType.Layout.SET || source.owner.layout == ObjectType.Layout.COLLECTION) {
                nav.navigate(R.id.dataViewNavigation, ObjectSetFragment.args(ctx = source.owner.id, space = space))
            } else {
                nav.navigate(R.id.objectNavigation, EditorFragment.args(ctx = source.owner.id, space = space))
            }
            vm.mark(entry)
        }.onFailure { Timber.w(it, "Failed to open discussion owner"); toast(getString(R.string.discussions_feed_navigation_error)) }
    }

    private fun openMessage(entry: DiscussionsEntry) {
        runCatching {
            if (entry.source.discussion) {
                findNavController().navigate(R.id.discussionScreen, DiscussionFragment.args(
                    ctx = entry.source.chat, space = space, startAtMessage = entry.message.id,
                    parentTitle = entry.source.owner.name
                ))
            } else {
                findNavController().navigate(R.id.chatScreen, ChatFragment.args(space = space, ctx = entry.source.chat,
                    startAtMessage = entry.message.id, popUpToVault = false))
            }
            vm.mark(entry)
        }.onFailure { Timber.w(it, "Failed to open discussion message"); toast(getString(R.string.discussions_feed_navigation_error)) }
    }

    companion object {
        private const val SPACE_KEY = "arg.space.discussions.space"
        fun args(space: Id) = bundleOf(SPACE_KEY to space)
    }
}
