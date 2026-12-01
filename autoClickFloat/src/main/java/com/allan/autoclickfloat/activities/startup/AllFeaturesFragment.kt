package com.allan.autoclickfloat.activities.startup

import androidx.navigation.fragment.findNavController
import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Context.POWER_SERVICE
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import androidx.core.net.toUri
import com.allan.autoclickfloat.activities.autofs.canWrite
import com.allan.autoclickfloat.activities.autofs.goToManageSetting
import com.allan.autoclickfloat.activities.coverscreen.CoverScreenFloatingView
import com.allan.autoclickfloat.consts.Const
import com.allan.autoclickfloat.databinding.AllFeaturesFragmentBinding
import com.au.module_android.click.onClick
import com.au.module_android.log.logd
import com.au.module_androidui.dialogs.ConfirmCenterDialog
import com.au.module_androidui.ui.bindings.BindingFragment
import com.au.module_androidui.ui.startActivityFix
import com.au.module_simplepermission.gotoFloatWindowPermission
import com.au.module_simplepermission.hasFloatWindowPermission
import com.au.module_simplepermission.hasPermission

class AllFeaturesFragment : BindingFragment<AllFeaturesFragmentBinding>() {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.autoClickButton.onClick {
            findNavController().navigate(com.allan.autoclickfloat.R.id.autoContinuousClickActivityFragment)
        }

        binding.coverScreenBtn.onClick {
            if (requireContext().hasFloatWindowPermission()) {
                CoverScreenFloatingView.getInstance().show(0, 0, Const.rotationLiveData.value!!)
            } else {
                ConfirmCenterDialog.show(childFragmentManager,
                    "请授予悬浮窗权限",
                    "请点击确定，跳转去设置，找到应用「AShoot辅助点击方案」开启悬浮窗权限。",
                    "确定") {
                    requireActivity().gotoFloatWindowPermission()
                    it.dismissAllowingStateLoss()
                }
            }
        }

        binding.recordModeBtn.onClick {
            findNavController().navigate(com.allan.autoclickfloat.R.id.recordProjectsAllFragment)
        }

        binding.nongyaoBtn.onClick {
            findNavController().navigate(com.allan.autoclickfloat.R.id.nongyaoFragment)
        }

        binding.debugBtn.onClick {
            findNavController().navigate(com.allan.autoclickfloat.R.id.autoFsScreenOnFragment)
        }

        binding.logSysBtn.onClick {
            findNavController().navigate(com.au.logsystem.R.id.logFlow)
        }

        Const.autoOnePoint.autoOnePointOpenLiveData.observe(viewLifecycleOwner) {
            if (it) {
                binding.autoClickButton.text = "自动点击（开启中）"
            } else {
                binding.autoClickButton.text = "自动点击"
            }
        }

        binding.autoFsBtn.onClick(paddingTime = 50) {
            val tag = binding.autoFsBtn.tag
            if (tag == null) {
                binding.autoFsBtn.tag = 1
                return@onClick
            }

            if (tag == 1) {
                binding.autoFsBtn.tag = 2
                return@onClick
            }

            binding.autoFsBtn.tag = null

            val alarmManager: AlarmManager = requireContext().getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val hasBootReceiverPermission = requireContext().hasPermission(Manifest.permission.RECEIVE_BOOT_COMPLETED)
            logd { "allanAlarm hasBootReceiverPermission $hasBootReceiverPermission" }

            if (alarmManager.canScheduleExactAlarms()) {
                if (canWrite(requireContext())) {
                    val packageName: String = requireContext().packageName
                    val pm = requireContext().getSystemService(POWER_SERVICE) as PowerManager
                    if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                        ConfirmCenterDialog.show(childFragmentManager, "设置", "本功能需要“无限制 - 不采取任何限制措施”的电池管理设置，给予授权。", "OK", "取消",
                            cancelBlock = {
                            }, sureClick = {
                                val intent = Intent()
                                intent.setAction(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                intent.setData("package:$packageName".toUri())
                                startActivityFix(intent)
                                it.dismiss()
                            })
                    } else {
                        findNavController().navigate(com.allan.autoclickfloat.R.id.autoStartAlarmFragment)
                    }
                } else {
                    ConfirmCenterDialog.show(childFragmentManager, "设置", "本功能需要调节亮度，即将跳转到系统设置，给予授权。", "OK", "取消",
                        cancelBlock = {
                        }, sureClick = {
                            goToManageSetting(requireActivity())
                            it.dismiss()
                        })
                }
            } else {
                ConfirmCenterDialog.show(childFragmentManager, "设置", "本功能需要精确闹钟权限，即将跳转到系统设置，给予授权。", "OK", "取消",
                    cancelBlock = {
                    }, sureClick = {
                        startActivityFix(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                        it.dismiss()
                    })
            }
        }
    }
}