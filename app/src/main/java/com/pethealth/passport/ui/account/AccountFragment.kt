package com.pethealth.passport.ui.account

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.pethealth.passport.R
import com.pethealth.passport.databinding.FragmentAccountBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible

class AccountFragment : Fragment() {

    private var _binding: FragmentAccountBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AccountViewModel by viewModels {
        viewModelFactory { AccountViewModel(container.accountRepository, container.syncRepository) }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAccountBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnLogin.setOnClickListener {
            viewModel.login(
                binding.editEmail.text?.toString().orEmpty(),
                binding.editPassword.text?.toString().orEmpty()
            )
        }
        binding.btnRegister.setOnClickListener {
            viewModel.register(
                binding.editEmail.text?.toString().orEmpty(),
                binding.editPassword.text?.toString().orEmpty(),
                binding.editRegisterName.text?.toString().orEmpty()
            )
        }
        binding.btnResetPassword.setOnClickListener {
            viewModel.resetPassword(binding.editEmail.text?.toString().orEmpty())
        }
        binding.btnSaveName.setOnClickListener {
            viewModel.updateDisplayName(binding.editDisplayName.text?.toString().orEmpty())
        }
        binding.btnLogout.setOnClickListener { viewModel.logout() }
        binding.btnSyncNow.setOnClickListener { viewModel.syncNow() }

        collectFlow(viewModel.state) { state ->
            binding.txtConfigWarning.visible(!state.isConfigured)
            val loggedIn = state.user != null
            binding.containerLoggedIn.visible(loggedIn)
            binding.containerLoggedOut.visible(!loggedIn)
            binding.btnLogin.isEnabled = !state.loading
            binding.btnRegister.isEnabled = !state.loading
            binding.btnResetPassword.isEnabled = !state.loading
            binding.btnSaveName.isEnabled = !state.loading
            binding.btnSyncNow.isEnabled = loggedIn && !state.syncing
            binding.btnSyncNow.text = if (state.syncing) {
                getString(R.string.account_sync_now) + "..."
            } else {
                getString(R.string.account_sync_now)
            }
            if (loggedIn) {
                val user = state.user!!
                val profile = state.profile
                binding.txtAccountEmail.text = user.email ?: user.uid
                val linked = state.linkedUid
                binding.txtLinkedLocal.text = if (linked != null) {
                    getString(R.string.account_linked_local, linked, container.settings.localUserId)
                } else {
                    getString(R.string.account_local_unlinked, container.settings.localUserId)
                }
                if (binding.editDisplayName.text?.toString().isNullOrBlank()) {
                    binding.editDisplayName.setText(profile?.displayName.orEmpty())
                }
            }
            state.message?.let {
                toast(it)
                viewModel.consumeTransientMessage()
            }
            state.error?.let {
                toast(it)
                viewModel.consumeTransientMessage()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
