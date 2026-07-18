package com.shopcreditor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.shopcreditor.ui.ShopCreditorApp
import dagger.hilt.android.AndroidEntryPoint
import com.shopcreditor.security.AppLockManager
import javax.inject.Inject

@AndroidEntryPoint class MainActivity:ComponentActivity(){@Inject lateinit var appLock:AppLockManager;override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);enableEdgeToEdge();setContent{ShopCreditorApp()}};override fun onStop(){super.onStop();appLock.lock()}}
