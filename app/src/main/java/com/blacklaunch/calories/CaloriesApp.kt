package com.blacklaunch.calories

import android.app.Application
import com.blacklaunch.calories.data.CatalogDb
import com.blacklaunch.calories.data.Prefs
import com.blacklaunch.calories.data.Repo
import com.blacklaunch.calories.data.UserDb

class CaloriesApp : Application() {
    val prefs by lazy { Prefs(this) }
    val repo by lazy { Repo(CatalogDb.open(this), UserDb.open(this)) }
}
