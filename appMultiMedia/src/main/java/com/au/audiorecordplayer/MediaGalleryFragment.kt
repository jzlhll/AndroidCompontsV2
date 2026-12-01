package com.au.audiorecordplayer

import androidx.navigation.fragment.findNavController
import androidx.fragment.app.Fragment
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import com.au.audiorecordplayer.bt.BleTestFragment
import com.au.module_android.click.onClick
import com.au.module_androidui.widget.FlowLayout
import com.au.module_cached.delegate.AppDataStoreStringCache

class MediaGalleryFragment : Fragment(R.layout.activity_media_gallery) {
    private var currentBgColorStr by AppDataStoreStringCache("media_gallery_background_index", "")

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val flowLayout = requireView().findViewById<FlowLayout>(R.id.flowLayout)
        for (i in 1..300) {
            flowLayout.addView(TextView(requireContext()).also {
                it.setTextColor(Color.BLACK)
                it.text = "item $i"
            })
        }

        initJumps()
        initChangeColors()
    }

    private fun initJumps() {
        requireView().findViewById<View>(R.id.audioRecorder).onClick {
            findNavController().navigate(R.id.audioRecorderTestFragment)
        }
        requireView().findViewById<View>(R.id.audioPlayer).onClick {
            findNavController().navigate(R.id.audioPlayerTestFragment)
        }
        requireView().findViewById<View>(R.id.bluetooth).onClick {
            findNavController().navigate(R.id.bleTestFragment)
        }
        requireView().findViewById<View>(R.id.bluetoothBle).onClick {
            findNavController().navigate(R.id.bleTestFragment, Bundle().apply { putBoolean(BleTestFragment.IS_BLE, true) })
        }
        requireView().findViewById<View>(R.id.camera1).onClick {
            findNavController().navigate(R.id.camera1Fragment)
        }
        requireView().findViewById<View>(R.id.camera1TextureView).onClick {
            findNavController().navigate(R.id.camera1Fragment)
        }
        requireView().findViewById<View>(R.id.camera2).onClick {
            findNavController().navigate(R.id.camera2Fragment)
        }
        requireView().findViewById<View>(R.id.camerax).onClick {
            findNavController().navigate(R.id.cameraXFragment)
        }
        requireView().findViewById<View>(R.id.drawView).onClick {
            findNavController().navigate(R.id.drawTestFragment)
        }
        requireView().findViewById<View>(R.id.returnFaceBtn).onClick {
            findNavController().navigate(R.id.returnYourFaceFragment)
        }
        requireView().findViewById<View>(R.id.translateParticleFull).onClick {
            findNavController().navigate(R.id.particleOverlay)
        }
        requireView().findViewById<View>(R.id.translateParticleActivity).onClick {
            findNavController().navigate(R.id.transparentParticleFragment)
        }
    }

    private fun initChangeColors() {
        // 获取主ScrollView
        val mainView = requireView().findViewById<ScrollView>(R.id.main)

        if (currentBgColorStr.isNotEmpty()) {
            mainView.setBackgroundColor(Color.parseColor(currentBgColorStr))
        }

        // 红色按钮
        requireView().findViewById<View>(R.id.changeColor1).onClick {
            mainView.setBackgroundColor(Color.parseColor("#ff8800"))
            currentBgColorStr = "#ff8800"
        }

        // 绿色按钮
        requireView().findViewById<View>(R.id.changeColor2).onClick {
            mainView.setBackgroundColor(Color.parseColor("#008800"))
            currentBgColorStr = "#008800"
        }

        // 黑色按钮
        requireView().findViewById<View>(R.id.changeColor3).onClick {
            mainView.setBackgroundColor(Color.parseColor("#111111"))
            currentBgColorStr = "#111111"
        }

        // 灰色按钮
        requireView().findViewById<View>(R.id.changeColor4).onClick {
            mainView.setBackgroundColor(Color.parseColor("#eeeeee"))
            currentBgColorStr = "#fefefe"
        }

        // 蓝色按钮
        requireView().findViewById<View>(R.id.changeColor5).onClick {
            mainView.setBackgroundColor(Color.parseColor("#4460ff"))
            currentBgColorStr = "#4460ff"
        }
    }
}
