package com.example.ksheerasagara

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("ksheera_sagara_real_world", MODE_PRIVATE) }
    private var currentUserId: String = ""
    private val green = Color.rgb(22, 138, 83)
    private val darkGreen = Color.rgb(8, 79, 49)
    private val red = Color.rgb(198, 55, 48)
    private val blue = Color.rgb(32, 108, 190)
    private val bg = Color.rgb(244, 250, 247)
    private val card = Color.WHITE
    private val textDark = Color.rgb(35, 45, 40)
    private val softGreen = Color.rgb(228, 247, 236)
    private val softBlue = Color.rgb(230, 242, 255)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentUserId = prefs.getString("current_user", "") ?: ""
        if (currentUserId.isBlank()) showAuthScreen() else showDashboard()
    }

    private fun showAuthScreen(registerMode: Boolean = false) {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(bg)
        val root = vertical()
        root.setPadding(dp(22), dp(28), dp(22), dp(22))
        scroll.addView(root)

        val title = tv("🐄 Ksheera-Sagara", 30, darkGreen, true)
        title.gravity = Gravity.CENTER
        root.addView(title)
        val sub = tv("Dairy Profit/Loss Calculator", 16, Color.DKGRAY, false)
        sub.gravity = Gravity.CENTER
        root.addView(sub)
        root.addView(space(18))

        val box = cardLayout()
        root.addView(box)
        box.addView(tv(if (registerMode) "Create Farmer Account" else "Farmer Login", 22, textDark, true))
        box.addView(tv("Your dairy records are saved separately for each user on this phone.", 14, Color.GRAY, false))
        box.addView(space(12))

        val name = input("Farmer name")
        if (registerMode) box.addView(name)
        val user = input("User ID / Phone number")
        val pass = input("Password")
        pass.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        box.addView(user)
        box.addView(pass)

        val actionButton = primaryButton(if (registerMode) "Create Account" else "Login") {
            hideKeyboard()
            val userId = user.text.toString().trim().lowercase(Locale.getDefault())
            val password = pass.text.toString().trim()
            if (userId.isBlank() || password.length < 4) {
                toast("Enter user ID and password with minimum 4 characters")
                return@primaryButton
            }
            if (registerMode) {
                val farmerName = name.text.toString().trim()
                if (farmerName.isBlank()) {
                    toast("Enter farmer name")
                    return@primaryButton
                }
                if (prefs.contains("user_${userId}_hash")) {
                    toast("Account already exists. Please login.")
                    return@primaryButton
                }
                prefs.edit()
                    .putString("user_${userId}_name", farmerName)
                    .putString("user_${userId}_hash", hash(password))
                    .putString("current_user", userId)
                    .apply()
                currentUserId = userId
                seedUserIfEmpty()
                toast("Account created successfully")
                showDashboard()
            } else {
                val savedHash = prefs.getString("user_${userId}_hash", null)
                if (savedHash == null || savedHash != hash(password)) {
                    toast("Invalid login. Create account if you are new.")
                    return@primaryButton
                }
                prefs.edit().putString("current_user", userId).apply()
                currentUserId = userId
                toast("Login successful")
                showDashboard()
            }
        }
        box.addView(actionButton)
        box.addView(secondaryButton(if (registerMode) "Already have an account? Login" else "New farmer? Create account") {
            showAuthScreen(!registerMode)
        })
        box.addView(secondaryButton("Use Demo Account") {
            createDemoUser()
            showDashboard()
        })
        setContentView(scroll)
    }

    private fun showDashboard() {
        seedUserIfEmpty()
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(bg)
        val root = vertical()
        root.setPadding(dp(16), dp(18), dp(16), dp(24))
        scroll.addView(root)
        addHeader(root, "Dashboard")

        val summary = calculateSummary()
        root.addView(metricCard("Financial Health", if (summary.net >= 0) "PROFIT" else "LOSS", if (summary.net >= 0) green else red))
        root.addView(metricGrid(summary))

        val nav = cardLayout()
        nav.addView(tv("Quick Actions", 20, textDark, true))
        nav.addView(rowButtons("Add Income", "Add Expense") { which -> if (which == 0) showIncomeScreen() else showExpenseScreen() })
        nav.addView(rowButtons("Cow Analysis", "Monthly Summary") { which -> if (which == 0) showCowAnalysis() else showMonthlySummary() })
        nav.addView(rowButtons("Share Report", "Reset My Data") { which -> if (which == 0) shareCurrentSummary() else confirmReset() })
        root.addView(nav)

        val suggestionBox = cardLayout()
        suggestionBox.addView(tv("Smart Suggestions", 20, textDark, true))
        getSuggestions(summary).forEach { suggestionBox.addView(tv("• $it", 15, Color.DKGRAY, false)) }
        root.addView(suggestionBox)
        setContentView(scroll)
    }

    private fun showIncomeScreen() {
        val scroll = baseScreen("Income Log")
        val root = scroll.getChildAt(0) as LinearLayout
        val box = cardLayout()
        box.addView(tv("Add Milk Slip Entry", 20, textDark, true))
        val date = input("Date (YYYY-MM-DD)", today())
        val cow = input("Cow Name / ID", "Lakshmi")
        val liters = input("Milk Liters", "10")
        val fat = input("Fat %", "4.0")
        val snf = input("SNF %", "8.5")
        val rate = input("Rate per Liter", "42")
        listOf(date, cow, liters, fat, snf, rate).forEach { box.addView(it) }
        box.addView(primaryButton("Save Income") {
            val l = liters.num()
            val r = rate.num()
            if (date.text.isBlank() || cow.text.isBlank() || l <= 0 || r <= 0) {
                toast("Enter valid date, cow, liters and rate")
                return@primaryButton
            }
            val obj = JSONObject()
                .put("id", System.currentTimeMillis().toString())
                .put("date", date.text.toString().trim())
                .put("cow", cow.text.toString().trim())
                .put("liters", l)
                .put("fat", fat.num())
                .put("snf", snf.num())
                .put("rate", r)
                .put("amount", l * r)
            append("income", obj)
            toast("Income saved")
            showIncomeScreen()
        })
        root.addView(box)
        addIncomeList(root)
        setContentView(scroll)
    }

    private fun showExpenseScreen() {
        val scroll = baseScreen("Expense Log")
        val root = scroll.getChildAt(0) as LinearLayout
        val box = cardLayout()
        box.addView(tv("Add Expense", 20, textDark, true))
        val date = input("Date (YYYY-MM-DD)", today())
        val category = Spinner(this)
        val cats = arrayOf("Fodder", "Medical", "Labor", "Electricity", "Vet Visit", "Transport", "Other")
        category.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, cats)
        val amount = input("Amount", "500")
        val desc = input("Description", "Feed purchase")
        box.addView(date)
        box.addView(label("Category"))
        box.addView(category)
        box.addView(amount)
        box.addView(desc)
        box.addView(primaryButton("Save Expense") {
            val a = amount.num()
            if (date.text.isBlank() || a <= 0) {
                toast("Enter valid date and amount")
                return@primaryButton
            }
            val obj = JSONObject()
                .put("id", System.currentTimeMillis().toString())
                .put("date", date.text.toString().trim())
                .put("category", category.selectedItem.toString())
                .put("amount", a)
                .put("description", desc.text.toString().trim())
            append("expenses", obj)
            toast("Expense saved")
            showExpenseScreen()
        })
        root.addView(box)
        addExpenseList(root)
        setContentView(scroll)
    }

    private fun showCowAnalysis() {
        val scroll = baseScreen("Cow-wise Analysis")
        val root = scroll.getChildAt(0) as LinearLayout
        val income = array("income")
        val map = linkedMapOf<String, DoubleArray>()
        for (i in 0 until income.length()) {
            val item = income.getJSONObject(i)
            val cow = item.optString("cow", "Unknown")
            val data = map.getOrPut(cow) { doubleArrayOf(0.0, 0.0) }
            data[0] += item.optDouble("liters", 0.0)
            data[1] += item.optDouble("amount", 0.0)
        }
        val box = cardLayout()
        box.addView(tv("Cow Performance", 20, textDark, true))
        if (map.isEmpty()) box.addView(tv("No income entries yet.", 15, Color.GRAY, false))
        var bestCow = "-"
        var bestIncome = -1.0
        map.forEach { (cow, data) ->
            if (data[1] > bestIncome) { bestIncome = data[1]; bestCow = cow }
            box.addView(divider())
            box.addView(tv("🐄 $cow", 18, darkGreen, true))
            box.addView(tv("Milk: ${moneyless(data[0])} L", 15, textDark, false))
            box.addView(tv("Income: ₹${money(data[1])}", 15, textDark, false))
            box.addView(tv("Average value/liter: ₹${money(if (data[0] > 0) data[1] / data[0] else 0.0)}", 15, textDark, false))
        }
        if (bestIncome >= 0) box.addView(metricCard("Most Valuable Cow", bestCow, blue))
        root.addView(box)
        setContentView(scroll)
    }

    private fun showMonthlySummary() {
        val scroll = baseScreen("Monthly Summary")
        val root = scroll.getChildAt(0) as LinearLayout
        val filter = cardLayout()
        filter.addView(tv("Select Month", 20, textDark, true))
        val month = input("Month (YYYY-MM)", SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date()))
        filter.addView(month)
        val resultContainer = vertical()
        filter.addView(primaryButton("View Summary") { renderMonth(resultContainer, month.text.toString().trim()) })
        filter.addView(secondaryButton("Share This Month") { shareMonth(month.text.toString().trim()) })
        root.addView(filter)
        root.addView(resultContainer)
        renderMonth(resultContainer, month.text.toString().trim())
        setContentView(scroll)
    }

    private fun renderMonth(container: LinearLayout, month: String) {
        container.removeAllViews()
        val cleanMonth = if (month.length >= 7) month.substring(0, 7) else SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date())
        val s = calculateSummary(cleanMonth)
        val box = cardLayout()
        box.addView(tv("Summary for $cleanMonth", 20, textDark, true))
        box.addView(metricGrid(s))
        box.addView(tv("Expense Distribution", 18, textDark, true))
        val dist = expenseDistribution(cleanMonth)
        if (dist.isEmpty()) box.addView(tv("No expenses recorded for this month.", 15, Color.GRAY, false))
        dist.forEach { (cat, amt) ->
            val percent = if (s.expense > 0) (amt / s.expense * 100).toInt() else 0
            box.addView(tv("$cat: ₹${money(amt)} ($percent%)", 15, Color.DKGRAY, false))
        }
        container.addView(box)
    }

    private fun addIncomeList(root: LinearLayout) {
        val box = cardLayout()
        box.addView(tv("Saved Income Entries", 20, textDark, true))
        val arr = array("income")
        if (arr.length() == 0) box.addView(tv("No income entries yet.", 15, Color.GRAY, false))
        for (i in arr.length() - 1 downTo 0) {
            val item = arr.getJSONObject(i)
            box.addView(divider())
            box.addView(tv("${item.optString("date")} • ${item.optString("cow")}", 16, textDark, true))
            box.addView(tv("${moneyless(item.optDouble("liters"))} L × ₹${money(item.optDouble("rate"))} = ₹${money(item.optDouble("amount"))}", 15, Color.DKGRAY, false))
            box.addView(secondaryButton("Delete") { deleteById("income", item.optString("id")); showIncomeScreen() })
        }
        root.addView(box)
    }

    private fun addExpenseList(root: LinearLayout) {
        val box = cardLayout()
        box.addView(tv("Saved Expense Entries", 20, textDark, true))
        val arr = array("expenses")
        if (arr.length() == 0) box.addView(tv("No expense entries yet.", 15, Color.GRAY, false))
        for (i in arr.length() - 1 downTo 0) {
            val item = arr.getJSONObject(i)
            box.addView(divider())
            box.addView(tv("${item.optString("date")} • ${item.optString("category")}", 16, textDark, true))
            box.addView(tv("₹${money(item.optDouble("amount"))} - ${item.optString("description")}", 15, Color.DKGRAY, false))
            box.addView(secondaryButton("Delete") { deleteById("expenses", item.optString("id")); showExpenseScreen() })
        }
        root.addView(box)
    }

    private fun addHeader(root: LinearLayout, title: String) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val left = tv("$title\n${farmerName()}", 22, darkGreen, true)
        left.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        row.addView(left)
        row.addView(secondaryButton("Logout") {
            prefs.edit().remove("current_user").apply()
            currentUserId = ""
            showAuthScreen()
        })
        root.addView(row)
        root.addView(space(8))
    }

    private fun baseScreen(title: String): ScrollView {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(bg)
        val root = vertical()
        root.setPadding(dp(16), dp(18), dp(16), dp(24))
        scroll.addView(root)
        addHeader(root, title)
        root.addView(secondaryButton("← Back to Dashboard") { showDashboard() })
        return scroll
    }

    private fun metricGrid(s: Summary): LinearLayout {
        val box = cardLayout()
        box.addView(tv("Money Metrics", 20, textDark, true))
        box.addView(twoMetrics("Income", "₹${money(s.income)}", green, "Expenses", "₹${money(s.expense)}", red))
        box.addView(twoMetrics("Net Profit/Loss", "₹${money(s.net)}", if (s.net >= 0) green else red, "Profit / Liter", "₹${money(s.profitPerLiter)}", blue))
        box.addView(twoMetrics("Milk Sold", "${moneyless(s.liters)} L", darkGreen, "Entries", "${s.incomeEntries + s.expenseEntries}", textDark))
        return box
    }

    private fun twoMetrics(a: String, av: String, ac: Int, b: String, bv: String, bc: Int): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(smallMetric(a, av, ac), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(smallMetric(b, bv, bc), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    private fun smallMetric(label: String, value: String, color: Int): LinearLayout {
        val box = vertical()
        box.setPadding(dp(10), dp(10), dp(10), dp(10))
        box.background = rounded(softBlue, 16, 0)
        val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        params.setMargins(dp(4), dp(6), dp(4), dp(6))
        box.layoutParams = params
        box.addView(tv(label, 13, Color.DKGRAY, false))
        box.addView(tv(value, 18, color, true))
        return box
    }

    private fun metricCard(label: String, value: String, color: Int): LinearLayout {
        val box = vertical()
        box.setPadding(dp(16), dp(16), dp(16), dp(16))
        val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        params.setMargins(0, dp(8), 0, dp(10))
        box.layoutParams = params
        box.background = rounded(if (color == red) Color.rgb(255, 235, 235) else softGreen, 22, color)
        box.addView(tv(label, 15, Color.DKGRAY, false))
        val v = tv(value, 30, color, true)
        v.gravity = Gravity.CENTER
        box.addView(v)
        return box
    }

    private fun rowButtons(a: String, b: String, action: (Int) -> Unit): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(primaryButton(a) { action(0) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(primaryButton(b) { action(1) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    private fun primaryButton(text: String, action: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.setTextColor(Color.WHITE)
        b.textSize = 14f
        b.isAllCaps = false
        b.background = rounded(green, 18, 0)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50))
        lp.setMargins(dp(4), dp(8), dp(4), dp(4))
        b.layoutParams = lp
        b.setOnClickListener { action() }
        return b
    }

    private fun secondaryButton(text: String, action: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.setTextColor(darkGreen)
        b.textSize = 14f
        b.isAllCaps = false
        b.background = rounded(Color.WHITE, 18, green)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46))
        lp.setMargins(dp(4), dp(6), dp(4), dp(4))
        b.layoutParams = lp
        b.setOnClickListener { action() }
        return b
    }

    private fun cardLayout(): LinearLayout {
        val box = vertical()
        box.setPadding(dp(16), dp(16), dp(16), dp(16))
        box.background = rounded(card, 22, Color.rgb(218, 232, 224))
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(8), 0, dp(12))
        box.layoutParams = lp
        return box
    }

    private fun vertical(): LinearLayout {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        return l
    }

    private fun tv(text: String, size: Int, color: Int, bold: Boolean): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size.toFloat()
        t.setTextColor(color)
        t.setPadding(dp(2), dp(3), dp(2), dp(3))
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        return t
    }

    private fun label(text: String): TextView = tv(text, 14, Color.DKGRAY, true)

    private fun input(hint: String, value: String = ""): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setText(value)
        e.textSize = 15f
        e.setSingleLine(true)
        e.setPadding(dp(12), dp(8), dp(12), dp(8))
        e.background = rounded(Color.WHITE, 16, Color.rgb(196, 216, 205))
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52))
        lp.setMargins(0, dp(7), 0, dp(7))
        e.layoutParams = lp
        return e
    }

    private fun divider(): View {
        val v = View(this)
        v.setBackgroundColor(Color.rgb(230, 235, 232))
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
        lp.setMargins(0, dp(10), 0, dp(10))
        v.layoutParams = lp
        return v
    }

    private fun space(h: Int): View {
        val v = View(this)
        v.layoutParams = LinearLayout.LayoutParams(1, dp(h))
        return v
    }

    private fun rounded(fill: Int, radius: Int, stroke: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = dp(radius).toFloat()
        if (stroke != 0) g.setStroke(dp(1), stroke)
        return g
    }

    private fun append(type: String, obj: JSONObject) {
        val arr = array(type)
        arr.put(obj)
        prefs.edit().putString(key(type), arr.toString()).apply()
    }

    private fun deleteById(type: String, id: String) {
        val old = array(type)
        val newArr = JSONArray()
        for (i in 0 until old.length()) {
            val item = old.getJSONObject(i)
            if (item.optString("id") != id) newArr.put(item)
        }
        prefs.edit().putString(key(type), newArr.toString()).apply()
    }

    private fun array(type: String): JSONArray {
        return try { JSONArray(prefs.getString(key(type), "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
    }

    private fun key(type: String): String = "${currentUserId}_$type"

    private fun calculateSummary(month: String? = null): Summary {
        val inc = array("income")
        val exp = array("expenses")
        var income = 0.0
        var expense = 0.0
        var liters = 0.0
        var incomeEntries = 0
        var expenseEntries = 0
        for (i in 0 until inc.length()) {
            val item = inc.getJSONObject(i)
            if (month == null || item.optString("date").startsWith(month)) {
                income += item.optDouble("amount", 0.0)
                liters += item.optDouble("liters", 0.0)
                incomeEntries++
            }
        }
        for (i in 0 until exp.length()) {
            val item = exp.getJSONObject(i)
            if (month == null || item.optString("date").startsWith(month)) {
                expense += item.optDouble("amount", 0.0)
                expenseEntries++
            }
        }
        val net = income - expense
        return Summary(income, expense, net, if (liters > 0) net / liters else 0.0, liters, incomeEntries, expenseEntries)
    }

    private fun expenseDistribution(month: String? = null): LinkedHashMap<String, Double> {
        val map = linkedMapOf<String, Double>()
        val arr = array("expenses")
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            if (month == null || item.optString("date").startsWith(month)) {
                val cat = item.optString("category", "Other")
                map[cat] = (map[cat] ?: 0.0) + item.optDouble("amount", 0.0)
            }
        }
        return map
    }

    private fun getSuggestions(s: Summary): List<String> {
        val dist = expenseDistribution()
        val highest = dist.maxByOrNull { it.value }
        val list = mutableListOf<String>()
        if (s.net < 0) list.add("Your expenses are higher than income. Reduce the highest cost category first.")
        if (s.profitPerLiter in 0.01..5.0) list.add("Profit per liter is low. Recheck feed cost and milk rate.")
        when (highest?.key) {
            "Fodder" -> list.add("Fodder cost is highest. Try home-grown fodder or bulk purchase.")
            "Medical", "Vet Visit" -> list.add("Medical cost is high. Plan regular cow health checkups.")
            "Electricity" -> list.add("Electricity cost is high. Use equipment only during required hours.")
            "Labor" -> list.add("Labor cost is high. Plan daily work to avoid extra labor dependency.")
        }
        if (list.isEmpty()) list.add("Your dairy finances look healthy. Keep recording entries daily.")
        list.add("Update income and expenses every day for correct monthly profit/loss.")
        return list
    }

    private fun shareCurrentSummary() {
        val s = calculateSummary()
        shareText("Ksheera-Sagara Dairy Report\nFarmer: ${farmerName()}\nTotal Income: ₹${money(s.income)}\nTotal Expenses: ₹${money(s.expense)}\nNet Profit/Loss: ₹${money(s.net)}\nProfit per Liter: ₹${money(s.profitPerLiter)}\nMilk Sold: ${moneyless(s.liters)} L")
    }

    private fun shareMonth(month: String) {
        val s = calculateSummary(month)
        shareText("Ksheera-Sagara Monthly Report ($month)\nFarmer: ${farmerName()}\nIncome: ₹${money(s.income)}\nExpenses: ₹${money(s.expense)}\nNet Profit/Loss: ₹${money(s.net)}\nProfit per Liter: ₹${money(s.profitPerLiter)}\nMilk Sold: ${moneyless(s.liters)} L")
    }

    private fun shareText(text: String) {
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_SUBJECT, "Ksheera-Sagara Report")
        intent.putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(intent, "Share Report"))
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setTitle("Reset My Data")
            .setMessage("This will delete only your income and expense records. Your account will remain.")
            .setPositiveButton("Reset") { _, _ ->
                prefs.edit().remove(key("income")).remove(key("expenses")).apply()
                toast("Data reset")
                showDashboard()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun seedUserIfEmpty() {
        if (array("income").length() > 0 || array("expenses").length() > 0) return
        val d = today().substring(0, 8)
        append("income", JSONObject().put("id", "s1").put("date", d + "01").put("cow", "Lakshmi").put("liters", 12.0).put("fat", 4.1).put("snf", 8.5).put("rate", 42.0).put("amount", 504.0))
        append("income", JSONObject().put("id", "s2").put("date", d + "02").put("cow", "Gowri").put("liters", 9.0).put("fat", 3.9).put("snf", 8.4).put("rate", 40.0).put("amount", 360.0))
        append("expenses", JSONObject().put("id", "s3").put("date", d + "02").put("category", "Fodder").put("amount", 300.0).put("description", "Feed bag"))
    }

    private fun createDemoUser() {
        val userId = "demo"
        prefs.edit()
            .putString("user_${userId}_name", "Demo Farmer")
            .putString("user_${userId}_hash", hash("1234"))
            .putString("current_user", userId)
            .apply()
        currentUserId = userId
        seedUserIfEmpty()
        toast("Demo login: demo / 1234")
    }

    private fun farmerName(): String = prefs.getString("user_${currentUserId}_name", currentUserId).orEmpty()

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(("ksheera_salt_$input").toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun EditText.num(): Double = text.toString().trim().toDoubleOrNull() ?: 0.0
    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    private fun money(v: Double): String = String.format(Locale.getDefault(), "%.2f", v)
    private fun moneyless(v: Double): String = String.format(Locale.getDefault(), "%.1f", v)
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(window.decorView.windowToken, 0)
    }

    data class Summary(
        val income: Double,
        val expense: Double,
        val net: Double,
        val profitPerLiter: Double,
        val liters: Double,
        val incomeEntries: Int,
        val expenseEntries: Int
    )
}
