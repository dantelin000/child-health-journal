package com.dantelin.healthjournal.i18n

import androidx.compose.runtime.staticCompositionLocalOf

/** App languages. SYSTEM follows the phone's language. */
enum class AppLanguage(val code: String, val nativeName: String) {
    SYSTEM("system", ""),
    ZH_HANS("zh-Hans", "简体中文"),
    ZH_HANT("zh-Hant", "繁體中文"),
    EN("en", "English");

    companion object {
        fun fromCode(code: String?): AppLanguage = entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

/** Picks the strings for a setting; [systemTag] is the phone's BCP-47 language tag, e.g. "zh-Hant-TW". */
fun stringsFor(language: AppLanguage, systemTag: String): Strings = when (language) {
    AppLanguage.ZH_HANS -> ZhHans
    AppLanguage.ZH_HANT -> ZhHant
    AppLanguage.EN -> En
    AppLanguage.SYSTEM -> {
        val tag = systemTag.lowercase()
        when {
            !tag.startsWith("zh") -> En
            "hant" in tag || "-tw" in tag || "-hk" in tag || "-mo" in tag -> ZhHant
            else -> ZhHans
        }
    }
}

val LocalStrings = staticCompositionLocalOf<Strings> { ZhHans }

/** Every piece of text the user sees. Stored record text is never translated, only how it is shown. */
interface Strings {
    val appName: String
    val back: String
    val clear: String
    val pleaseChoose: String
    val ok: String
    val cancel: String
    val gotIt: String
    val delete: String
    val edit: String
    val save: String
    val more: String
    val continueLabel: String
    val lockedTitle: String
    val lockedBody: String
    val unlock: String
    val unlockPromptTitle: String
    val unlockPromptSubtitle: String
    val history: String
    val sleepReport: String
    val settings: String
    val newRecord: String
    val addMemberFirst: String
    val addMemberFirstBody: String
    val copyLast: String
    val noRecords: String
    val documents: String
    val temperature: String
    val symptoms: String
    val sleep: String
    val medication: String
    val care: String
    val notes: String
    val noContent: String
    val asleepAt: String
    val awakeAt: String
    val editRecord: String
    val checkCopiedRecord: String
    val copyAsNew: String
    val deleteRecord: String
    val copiedHint: String
    val noMembersGoSettings: String
    val memberRequired: String
    val recordDate: String
    val recordTime: String
    val temperatureHint: String
    val sleepSection: String
    val replaceSleep: String
    val sleepStart: String
    val sleepEnd: String
    val sleepHint: String
    val symptomSection: String
    val symptomDetails: String
    val symptomDetailsHint: String
    val medicationField: String
    val medicationHint: String
    val careField: String
    val careHint: String
    val notesField: String
    val notesHint: String
    val undoDelete: String
    val remove: String
    val pickFiles: String
    val takePhoto: String
    val attachmentHint: String
    val saveRecord: String
    val saving: String
    val saveFailed: String
    val discardTitle: String
    val discardBody: String
    val discard: String
    val deleteRecordTitle: String
    val deleteRecordBody: String
    val calendar: String
    val listSearch: String
    val allMembers: String
    val keyword: String
    val keywordHint: String
    val prevMonth: String
    val nextMonth: String
    val thisMonth: String
    val noMatches: String
    val startDate: String
    val endDate: String
    val startAfterEnd: String
    val member: String
    val last30Days: String
    val sleepRecordsLabel: String
    val sleepNote: String
    val noSleepRecords: String
    val security: String
    val lockOnOpen: String
    val lockSupported: String
    val lockUnsupported: String
    val privacyNote: String
    val language: String
    val followSystem: String
    val transfer: String
    val transferEntry: String
    val transferEntryHint: String
    val addMember: String
    val editMember: String
    val memberName: String
    val memberNameHint: String
    val relationship: String
    val relationshipHint: String
    val birthday: String
    val healthNotes: String
    val healthNotesHint: String
    val saveMember: String
    val deleteMember: String
    val deleteMemberHint: String
    val deleteMemberTitle: String
    val cannotUndo: String
    val done: String
    val notDone: String
    val exportTitle: String
    val exportHint: String
    val exportButton: String
    val importTitle: String
    val importHint: String
    val importButton: String
    val serverTitle: String
    val serverHint: String
    val serverButton: String
    val importingServer: String
    val exporting: String
    val importing: String
    val passwordTooShort: String
    val passwordMismatch: String
    val setBackupPassword: String
    val enterBackupPassword: String
    val password: String
    val passwordAgain: String
    val passwordRemember: String
    val openDocument: String
    val noViewer: String
    val fromPhotos: String
    val fromFiles: String
    val noCamera: String
    val errMemberName: String
    val errRelationship: String
    val errHealthNotes: String
    val errMemberHasRecords: String
    val errOccurred: String
    val errChooseMember: String
    val errFieldTooLong: String
    val errTooManyFiles: String
    val errEmptyFile: String
    val errFileTooBig: String
    val errFileType: String
    val errReadFile: String
    val errWriteFile: String
    val errNotBackup: String
    val errBackupDamaged: String
    val errBackupIncomplete: String
    val errBackupPassword: String
    val errBackupNewer: String
    val errNotSqlite: String
    val errNoRecordsTable: String

    val colon: String
    val listSep: String
    fun membersCount(n: Int): String
    fun errorWith(message: String): String
    fun saveFailedWith(message: String): String
    fun cannotOpen(message: String): String
    fun legacyName(name: String): String
    fun legacySleep(text: String): String
    fun documentsCount(n: Int, max: Int): String
    fun newFile(name: String): String
    fun monthTitle(year: Int, month: Int): String
    fun jumpToLatest(year: Int, month: Int): String
    fun dayTitle(date: String, weekday: String, n: Int): String
    fun total(n: Int): String
    fun averageLabel(n: Int): String
    fun duration(minutes: Int): String
    val weekdays: List<String>
    val weekHead: List<String>
    fun symptomLabel(key: String): String
    fun errMemberExists(name: String): String
    fun errOpenDb(message: String): String
    fun exportDone(members: Int, records: Int, documents: Int): String
    fun importDone(added: Int, documents: Int, skipped: Int, members: Int): String
    fun serverImportDone(added: Int, documents: Int, skipped: Int, members: Int): String
    fun backupFileName(date: String): String
    fun photoName(date: String, n: Long): String
}

object ZhHans : Strings {
    override val colon = "："
    override val listSep = "、"
    override val appName = "家庭健康记录"
    override val back = "返回"
    override val clear = "清除"
    override val pleaseChoose = "请选择"
    override val ok = "确定"
    override val cancel = "取消"
    override val gotIt = "知道了"
    override val delete = "删除"
    override val edit = "编辑"
    override val save = "保存"
    override val more = "更多"
    override val continueLabel = "继续"
    override val lockedTitle = "家庭健康记录已锁定"
    override val lockedBody = "用指纹、面容或手机锁屏密码解锁。"
    override val unlock = "解锁"
    override val unlockPromptTitle = "解锁家庭健康记录"
    override val unlockPromptSubtitle = "用指纹、面容或手机锁屏密码"
    override val history = "历史记录"
    override val sleepReport = "睡眠统计"
    override val settings = "设置"
    override val newRecord = "新增记录"
    override val addMemberFirst = "先添加家人"
    override val addMemberFirstBody = "点这里到设置添加家人，或导入旧服务器数据、备份文件。"
    override val copyLast = "复制上一条"
    override val noRecords = "还没有记录。点右下角“新增记录”开始。"
    override val documents = "病例单"
    override val temperature = "体温"
    override val symptoms = "症状"
    override val sleep = "睡眠"
    override val medication = "用药"
    override val care = "就医"
    override val notes = "备注"
    override val noContent = "（无内容）"
    override val asleepAt = "入睡"
    override val awakeAt = "醒来"
    override val editRecord = "编辑记录"
    override val checkCopiedRecord = "检查并保存新记录"
    override val copyAsNew = "复制为新记录"
    override val deleteRecord = "删除这条记录"
    override val copiedHint = "已带入所选记录的家人和文字内容，时间设为现在。请检查，尤其是体温和用药；病例单不会复制。点“保存”后才会新增。"
    override val noMembersGoSettings = "还没有家人，先到设置添加"
    override val memberRequired = "家人 *"
    override val recordDate = "记录日期 *"
    override val recordTime = "时间 *"
    override val temperatureHint = "例如：38.2 °C，耳温"
    override val sleepSection = "🌙 睡眠时间（可留空）"
    override val replaceSleep = "用下面选择的时间替换原有睡眠记录"
    override val sleepStart = "入睡时间"
    override val sleepEnd = "醒来时间"
    override val sleepHint = "可以只填一个。醒来时间早于入睡时间时按次日计算。"
    override val symptomSection = "症状（可多选）"
    override val symptomDetails = "其他症状 / 补充说明"
    override val symptomDetailsHint = "何时开始、持续多久、咳嗽频率等"
    override val medicationField = "用药"
    override val medicationHint = "药名、剂量、用药时间及反应"
    override val careField = "就医与护理"
    override val careHint = "就诊情况、检查结果、护理措施"
    override val notesField = "备注"
    override val notesHint = "饮水、精神状态或其他观察"
    override val undoDelete = "撤销删除"
    override val remove = "移除"
    override val pickFiles = "选文件"
    override val takePhoto = "拍照"
    override val attachmentHint = "支持 PDF、JPG、PNG、WebP；每个最多 10 MB，每条记录最多 20 个。病例单加密保存在本机。"
    override val saveRecord = "保存记录"
    override val saving = "正在保存…"
    override val saveFailed = "保存失败"
    override val discardTitle = "放弃修改？"
    override val discardBody = "这条记录还有没保存的内容。"
    override val discard = "放弃"
    override val deleteRecordTitle = "删除这条记录？"
    override val deleteRecordBody = "记录和它的病例单都会从这台手机删除，不能恢复。"
    override val calendar = "月历"
    override val listSearch = "列表搜索"
    override val allMembers = "全部家人"
    override val keyword = "关键词"
    override val keywordHint = "症状、用药、病例单文件名…"
    override val prevMonth = "上个月"
    override val nextMonth = "下个月"
    override val thisMonth = "本月"
    override val noMatches = "没有符合条件的记录。"
    override val startDate = "开始日期"
    override val endDate = "结束日期"
    override val startAfterEnd = "开始日期不能晚于结束日期。"
    override val member = "家人"
    override val last30Days = "最近 30 天"
    override val sleepRecordsLabel = "条睡眠记录"
    override val sleepNote = "日期是记录日期。醒来早于入睡按次日计算；只填一个时间或旧文字记录不计算时长。"
    override val noSleepRecords = "没有符合条件的睡眠记录。"
    override val security = "安全"
    override val lockOnOpen = "打开 app 时要求解锁"
    override val lockSupported = "用指纹、面容或手机锁屏密码。"
    override val lockUnsupported = "手机还没设锁屏密码，暂时不能使用。"
    override val privacyNote = "所有记录和病例单都加密保存在这台手机里，不会上传到任何服务器。卸载 app 会删除全部数据，换手机或卸载前请先导出备份。"
    override val language = "语言"
    override val followSystem = "跟随系统"
    override val transfer = "记录转移"
    override val transferEntry = "备份、换手机、导入旧数据"
    override val transferEntryHint = "导出加密备份文件，在新手机导入；也可以导入旧服务器的数据库。"
    override val addMember = "添加家人"
    override val editMember = "编辑家人"
    override val memberName = "家人称呼 *"
    override val memberNameHint = "例如：自己、妈妈、小宝"
    override val relationship = "与我的关系"
    override val relationshipHint = "例如：本人、母亲、女儿"
    override val birthday = "出生日期"
    override val healthNotes = "健康备注"
    override val healthNotesHint = "过敏史、慢性病或其他需要留意的信息"
    override val saveMember = "保存家人"
    override val deleteMember = "删除这位家人"
    override val deleteMemberHint = "只有还没有任何记录的家人可以删除。改称呼后，旧记录里的原称呼仍会保留。"
    override val deleteMemberTitle = "删除这位家人？"
    override val cannotUndo = "删除后不能恢复。"
    override val done = "完成"
    override val notDone = "没有完成"
    override val exportTitle = "导出加密备份"
    override val exportHint = "把全部家人、记录和病例单打包成一个 .chjbackup 文件，用你设定的密码加密。可以存到电脑、网盘，或发到新手机。忘记密码就无法恢复。"
    override val exportButton = "导出备份文件"
    override val importTitle = "导入备份（换手机）"
    override val importHint = "选择之前导出的 .chjbackup 文件并输入密码。会合并到本机，已经存在的同一条记录不会重复导入。安卓版和 iOS 版用同一种文件。"
    override val importButton = "导入备份文件"
    override val serverTitle = "从旧服务器导入"
    override val serverHint = "在服务器上找到数据库文件（默认 /var/lib/child-health/health.sqlite3，或每日备份目录里的快照），传到手机后在这里选择。家人、记录和病例单会全部带入；账号和登录信息不会导入。可以重复导入，不会产生重复记录。"
    override val serverButton = "选择服务器数据库文件"
    override val importingServer = "正在导入旧数据…"
    override val exporting = "正在加密导出…"
    override val importing = "正在解密导入…"
    override val passwordTooShort = "密码至少 6 位。"
    override val passwordMismatch = "两次输入的密码不一样。"
    override val setBackupPassword = "设置备份密码"
    override val enterBackupPassword = "输入备份密码"
    override val password = "密码"
    override val passwordAgain = "再输入一次"
    override val passwordRemember = "请记好这个密码，导入时需要。忘记就无法恢复。"
    override val openDocument = "打开病例单"
    override val noViewer = "手机上没有能打开这个文件的应用。"
    override val fromPhotos = "从照片选"
    override val fromFiles = "从文件选"
    override val noCamera = "这台设备没有可用的相机。"
    override val errMemberName = "请填写家人称呼（不超过 100 字）。"
    override val errRelationship = "关系不能超过 100 字。"
    override val errHealthNotes = "健康备注不能超过 2000 字。"
    override val errMemberHasRecords = "这位家人还有记录，不能删除。"
    override val errOccurred = "请填写有效的记录时间。"
    override val errChooseMember = "请选择家人；还没有家人时，请先到设置中添加。"
    override val errFieldTooLong = "每项内容不能超过 4000 字。"
    override val errTooManyFiles = "每条记录最多保存 20 个病例单，请新建另一条记录。"
    override val errEmptyFile = "病例单不能为空文件。"
    override val errFileTooBig = "每个病例单不能超过 10 MB。"
    override val errFileType = "病例单仅支持 PDF、JPG、PNG 或 WebP，文件内容须与扩展名一致。"
    override val errReadFile = "读不到所选文件。"
    override val errWriteFile = "无法写入所选位置。"
    override val errNotBackup = "这不是家庭健康记录的备份文件。"
    override val errBackupDamaged = "备份文件已损坏。"
    override val errBackupIncomplete = "备份文件不完整，可能没有传完。"
    override val errBackupPassword = "密码不对，或者备份文件已损坏。"
    override val errBackupNewer = "这个备份来自更新版本的 app，请先升级。"
    override val errNotSqlite = "这不是 SQLite 数据库文件。"
    override val errNoRecordsTable = "这个数据库里没有健康记录表，请确认选的是 health.sqlite3。"

    override fun membersCount(n: Int) = "我的家人（$n 位）"
    override fun errorWith(message: String) = "出错了：$message"
    override fun saveFailedWith(message: String) = "保存失败：$message"
    override fun cannotOpen(message: String) = "打不开病例单：$message"
    override fun legacyName(name: String) = "$name（原记录称呼）"
    override fun legacySleep(text: String) = "原有睡眠记录：$text"
    override fun documentsCount(n: Int, max: Int) = "病例单（$n / $max）"
    override fun newFile(name: String) = "新：$name"
    override fun monthTitle(year: Int, month: Int) = "$year 年 $month 月"
    override fun jumpToLatest(year: Int, month: Int) = "本月没有匹配，跳到最近匹配的 $year 年 $month 月"
    override fun dayTitle(date: String, weekday: String, n: Int) = "$date $weekday · $n 条"
    override fun total(n: Int) = "共 $n 条"
    override fun averageLabel(n: Int) = "平均时长 · $n 条可计算"
    override fun duration(minutes: Int) = "${minutes / 60} 小时 ${minutes % 60} 分"
    override val weekdays = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    override val weekHead = listOf("一", "二", "三", "四", "五", "六", "日")
    override fun symptomLabel(key: String) = when (key) {
        "low_fever" -> "低烧"; "fever_38" -> "发热 38°C"; "fever_39" -> "高烧 39°C"
        "vomiting" -> "呕吐"; "runny_nose" -> "流鼻涕"; "cough" -> "咳嗽"; else -> key
    }
    override fun errMemberExists(name: String) = "已经有叫“$name”的家人，请换一个称呼。"
    override fun errOpenDb(message: String) = "打不开这个数据库文件：$message"
    override fun exportDone(members: Int, records: Int, documents: Int) =
        "已导出 $members 位家人、$records 条记录、$documents 个病例单。请把文件和密码分开保存。"
    override fun importDone(added: Int, documents: Int, skipped: Int, members: Int) =
        "导入了 $added 条记录、$documents 个病例单；$skipped 条本机已有，已跳过。家人共 $members 位。"
    override fun serverImportDone(added: Int, documents: Int, skipped: Int, members: Int) =
        "从旧服务器导入了 $added 条记录、$documents 个病例单；$skipped 条之前已导入，已跳过。家人共 $members 位。"
    override fun backupFileName(date: String) = "家庭健康记录-$date.chjbackup"
    override fun photoName(date: String, n: Long) = "照片-$date-$n.jpg"
}

object ZhHant : Strings {
    override val colon = "："
    override val listSep = "、"
    override val appName = "家庭健康記錄"
    override val back = "返回"
    override val clear = "清除"
    override val pleaseChoose = "請選擇"
    override val ok = "確定"
    override val cancel = "取消"
    override val gotIt = "知道了"
    override val delete = "刪除"
    override val edit = "編輯"
    override val save = "儲存"
    override val more = "更多"
    override val continueLabel = "繼續"
    override val lockedTitle = "家庭健康記錄已鎖定"
    override val lockedBody = "用指紋、面容或手機鎖屏密碼解鎖。"
    override val unlock = "解鎖"
    override val unlockPromptTitle = "解鎖家庭健康記錄"
    override val unlockPromptSubtitle = "用指紋、面容或手機鎖屏密碼"
    override val history = "歷史記錄"
    override val sleepReport = "睡眠統計"
    override val settings = "設定"
    override val newRecord = "新增記錄"
    override val addMemberFirst = "先新增家人"
    override val addMemberFirstBody = "點這裡到設定新增家人，或匯入舊伺服器資料、備份檔案。"
    override val copyLast = "複製上一筆"
    override val noRecords = "還沒有記錄。點右下角「新增記錄」開始。"
    override val documents = "病例單"
    override val temperature = "體溫"
    override val symptoms = "症狀"
    override val sleep = "睡眠"
    override val medication = "用藥"
    override val care = "就醫"
    override val notes = "備註"
    override val noContent = "（無內容）"
    override val asleepAt = "入睡"
    override val awakeAt = "醒來"
    override val editRecord = "編輯記錄"
    override val checkCopiedRecord = "檢查並儲存新記錄"
    override val copyAsNew = "複製為新記錄"
    override val deleteRecord = "刪除這筆記錄"
    override val copiedHint = "已帶入所選記錄的家人和文字內容，時間設為現在。請檢查，尤其是體溫和用藥；病例單不會複製。點「儲存」後才會新增。"
    override val noMembersGoSettings = "還沒有家人，先到設定新增"
    override val memberRequired = "家人 *"
    override val recordDate = "記錄日期 *"
    override val recordTime = "時間 *"
    override val temperatureHint = "例如：38.2 °C，耳溫"
    override val sleepSection = "🌙 睡眠時間（可留空）"
    override val replaceSleep = "用下面選擇的時間取代原有睡眠記錄"
    override val sleepStart = "入睡時間"
    override val sleepEnd = "醒來時間"
    override val sleepHint = "可以只填一個。醒來時間早於入睡時間時按次日計算。"
    override val symptomSection = "症狀（可多選）"
    override val symptomDetails = "其他症狀 / 補充說明"
    override val symptomDetailsHint = "何時開始、持續多久、咳嗽頻率等"
    override val medicationField = "用藥"
    override val medicationHint = "藥名、劑量、用藥時間及反應"
    override val careField = "就醫與護理"
    override val careHint = "就診情況、檢查結果、護理措施"
    override val notesField = "備註"
    override val notesHint = "飲水、精神狀態或其他觀察"
    override val undoDelete = "復原刪除"
    override val remove = "移除"
    override val pickFiles = "選檔案"
    override val takePhoto = "拍照"
    override val attachmentHint = "支援 PDF、JPG、PNG、WebP；每個最多 10 MB，每筆記錄最多 20 個。病例單加密儲存在本機。"
    override val saveRecord = "儲存記錄"
    override val saving = "正在儲存…"
    override val saveFailed = "儲存失敗"
    override val discardTitle = "放棄修改？"
    override val discardBody = "這筆記錄還有沒儲存的內容。"
    override val discard = "放棄"
    override val deleteRecordTitle = "刪除這筆記錄？"
    override val deleteRecordBody = "記錄和它的病例單都會從這台手機刪除，無法復原。"
    override val calendar = "月曆"
    override val listSearch = "列表搜尋"
    override val allMembers = "全部家人"
    override val keyword = "關鍵字"
    override val keywordHint = "症狀、用藥、病例單檔名…"
    override val prevMonth = "上個月"
    override val nextMonth = "下個月"
    override val thisMonth = "本月"
    override val noMatches = "沒有符合條件的記錄。"
    override val startDate = "開始日期"
    override val endDate = "結束日期"
    override val startAfterEnd = "開始日期不能晚於結束日期。"
    override val member = "家人"
    override val last30Days = "最近 30 天"
    override val sleepRecordsLabel = "筆睡眠記錄"
    override val sleepNote = "日期是記錄日期。醒來早於入睡按次日計算；只填一個時間或舊文字記錄不計算時長。"
    override val noSleepRecords = "沒有符合條件的睡眠記錄。"
    override val security = "安全"
    override val lockOnOpen = "開啟 app 時要求解鎖"
    override val lockSupported = "用指紋、面容或手機鎖屏密碼。"
    override val lockUnsupported = "手機還沒設鎖屏密碼，暫時無法使用。"
    override val privacyNote = "所有記錄和病例單都加密儲存在這台手機裡，不會上傳到任何伺服器。解除安裝 app 會刪除全部資料，換手機或解除安裝前請先匯出備份。"
    override val language = "語言"
    override val followSystem = "跟隨系統"
    override val transfer = "記錄轉移"
    override val transferEntry = "備份、換手機、匯入舊資料"
    override val transferEntryHint = "匯出加密備份檔案，在新手機匯入；也可以匯入舊伺服器的資料庫。"
    override val addMember = "新增家人"
    override val editMember = "編輯家人"
    override val memberName = "家人稱呼 *"
    override val memberNameHint = "例如：自己、媽媽、小寶"
    override val relationship = "與我的關係"
    override val relationshipHint = "例如：本人、母親、女兒"
    override val birthday = "出生日期"
    override val healthNotes = "健康備註"
    override val healthNotesHint = "過敏史、慢性病或其他需要留意的資訊"
    override val saveMember = "儲存家人"
    override val deleteMember = "刪除這位家人"
    override val deleteMemberHint = "只有還沒有任何記錄的家人可以刪除。改稱呼後，舊記錄裡的原稱呼仍會保留。"
    override val deleteMemberTitle = "刪除這位家人？"
    override val cannotUndo = "刪除後無法復原。"
    override val done = "完成"
    override val notDone = "沒有完成"
    override val exportTitle = "匯出加密備份"
    override val exportHint = "把全部家人、記錄和病例單打包成一個 .chjbackup 檔案，用你設定的密碼加密。可以存到電腦、雲端硬碟，或傳到新手機。忘記密碼就無法復原。"
    override val exportButton = "匯出備份檔案"
    override val importTitle = "匯入備份（換手機）"
    override val importHint = "選擇之前匯出的 .chjbackup 檔案並輸入密碼。會合併到本機，已存在的同一筆記錄不會重複匯入。安卓版和 iOS 版用同一種檔案。"
    override val importButton = "匯入備份檔案"
    override val serverTitle = "從舊伺服器匯入"
    override val serverHint = "在伺服器上找到資料庫檔案（預設 /var/lib/child-health/health.sqlite3，或每日備份目錄裡的快照），傳到手機後在這裡選擇。家人、記錄和病例單會全部帶入；帳號和登入資訊不會匯入。可以重複匯入，不會產生重複記錄。"
    override val serverButton = "選擇伺服器資料庫檔案"
    override val importingServer = "正在匯入舊資料…"
    override val exporting = "正在加密匯出…"
    override val importing = "正在解密匯入…"
    override val passwordTooShort = "密碼至少 6 位。"
    override val passwordMismatch = "兩次輸入的密碼不一樣。"
    override val setBackupPassword = "設定備份密碼"
    override val enterBackupPassword = "輸入備份密碼"
    override val password = "密碼"
    override val passwordAgain = "再輸入一次"
    override val passwordRemember = "請記好這個密碼，匯入時需要。忘記就無法復原。"
    override val openDocument = "開啟病例單"
    override val noViewer = "手機上沒有能開啟這個檔案的應用程式。"
    override val fromPhotos = "從照片選"
    override val fromFiles = "從檔案選"
    override val noCamera = "這台裝置沒有可用的相機。"
    override val errMemberName = "請填寫家人稱呼（不超過 100 字）。"
    override val errRelationship = "關係不能超過 100 字。"
    override val errHealthNotes = "健康備註不能超過 2000 字。"
    override val errMemberHasRecords = "這位家人還有記錄，無法刪除。"
    override val errOccurred = "請填寫有效的記錄時間。"
    override val errChooseMember = "請選擇家人；還沒有家人時，請先到設定中新增。"
    override val errFieldTooLong = "每項內容不能超過 4000 字。"
    override val errTooManyFiles = "每筆記錄最多儲存 20 個病例單，請新增另一筆記錄。"
    override val errEmptyFile = "病例單不能是空檔案。"
    override val errFileTooBig = "每個病例單不能超過 10 MB。"
    override val errFileType = "病例單僅支援 PDF、JPG、PNG 或 WebP，檔案內容須與副檔名一致。"
    override val errReadFile = "讀不到所選檔案。"
    override val errWriteFile = "無法寫入所選位置。"
    override val errNotBackup = "這不是家庭健康記錄的備份檔案。"
    override val errBackupDamaged = "備份檔案已損壞。"
    override val errBackupIncomplete = "備份檔案不完整，可能沒有傳完。"
    override val errBackupPassword = "密碼不對，或者備份檔案已損壞。"
    override val errBackupNewer = "這個備份來自較新版本的 app，請先升級。"
    override val errNotSqlite = "這不是 SQLite 資料庫檔案。"
    override val errNoRecordsTable = "這個資料庫裡沒有健康記錄表，請確認選的是 health.sqlite3。"

    override fun membersCount(n: Int) = "我的家人（$n 位）"
    override fun errorWith(message: String) = "出錯了：$message"
    override fun saveFailedWith(message: String) = "儲存失敗：$message"
    override fun cannotOpen(message: String) = "打不開病例單：$message"
    override fun legacyName(name: String) = "$name（原記錄稱呼）"
    override fun legacySleep(text: String) = "原有睡眠記錄：$text"
    override fun documentsCount(n: Int, max: Int) = "病例單（$n / $max）"
    override fun newFile(name: String) = "新：$name"
    override fun monthTitle(year: Int, month: Int) = "$year 年 $month 月"
    override fun jumpToLatest(year: Int, month: Int) = "本月沒有符合，跳到最近符合的 $year 年 $month 月"
    override fun dayTitle(date: String, weekday: String, n: Int) = "$date $weekday · $n 筆"
    override fun total(n: Int) = "共 $n 筆"
    override fun averageLabel(n: Int) = "平均時長 · $n 筆可計算"
    override fun duration(minutes: Int) = "${minutes / 60} 小時 ${minutes % 60} 分"
    override val weekdays = listOf("週一", "週二", "週三", "週四", "週五", "週六", "週日")
    override val weekHead = listOf("一", "二", "三", "四", "五", "六", "日")
    override fun symptomLabel(key: String) = when (key) {
        "low_fever" -> "低燒"; "fever_38" -> "發熱 38°C"; "fever_39" -> "高燒 39°C"
        "vomiting" -> "嘔吐"; "runny_nose" -> "流鼻水"; "cough" -> "咳嗽"; else -> key
    }
    override fun errMemberExists(name: String) = "已經有叫「$name」的家人，請換一個稱呼。"
    override fun errOpenDb(message: String) = "打不開這個資料庫檔案：$message"
    override fun exportDone(members: Int, records: Int, documents: Int) =
        "已匯出 $members 位家人、$records 筆記錄、$documents 個病例單。請把檔案和密碼分開保存。"
    override fun importDone(added: Int, documents: Int, skipped: Int, members: Int) =
        "匯入了 $added 筆記錄、$documents 個病例單；$skipped 筆本機已有，已略過。家人共 $members 位。"
    override fun serverImportDone(added: Int, documents: Int, skipped: Int, members: Int) =
        "從舊伺服器匯入了 $added 筆記錄、$documents 個病例單；$skipped 筆之前已匯入，已略過。家人共 $members 位。"
    override fun backupFileName(date: String) = "家庭健康記錄-$date.chjbackup"
    override fun photoName(date: String, n: Long) = "照片-$date-$n.jpg"
}

object En : Strings {
    override val colon = ": "
    override val listSep = ", "
    override val appName = "Family Health Record"
    override val back = "Back"
    override val clear = "Clear"
    override val pleaseChoose = "Choose"
    override val ok = "OK"
    override val cancel = "Cancel"
    override val gotIt = "OK"
    override val delete = "Delete"
    override val edit = "Edit"
    override val save = "Save"
    override val more = "More"
    override val continueLabel = "Continue"
    override val lockedTitle = "Family Health Record is locked"
    override val lockedBody = "Unlock with your fingerprint, face or phone screen lock."
    override val unlock = "Unlock"
    override val unlockPromptTitle = "Unlock Family Health Record"
    override val unlockPromptSubtitle = "Use your fingerprint, face or screen lock"
    override val history = "History"
    override val sleepReport = "Sleep report"
    override val settings = "Settings"
    override val newRecord = "New record"
    override val addMemberFirst = "Add a family member first"
    override val addMemberFirstBody = "Tap here to add family members in Settings, or import old server data or a backup file."
    override val copyLast = "Copy last record"
    override val noRecords = "No records yet. Tap \"New record\" to start."
    override val documents = "Documents"
    override val temperature = "Temperature"
    override val symptoms = "Symptoms"
    override val sleep = "Sleep"
    override val medication = "Medication"
    override val care = "Care"
    override val notes = "Notes"
    override val noContent = "(empty)"
    override val asleepAt = "Asleep"
    override val awakeAt = "Awake"
    override val editRecord = "Edit record"
    override val checkCopiedRecord = "Check and save new record"
    override val copyAsNew = "Copy as new record"
    override val deleteRecord = "Delete this record"
    override val copiedHint = "The family member and text were copied and the time is set to now. Please check, especially temperature and medication. Documents are not copied. Nothing is added until you tap Save."
    override val noMembersGoSettings = "No family members yet. Add one in Settings"
    override val memberRequired = "Family member *"
    override val recordDate = "Date *"
    override val recordTime = "Time *"
    override val temperatureHint = "e.g. 38.2 °C, ear"
    override val sleepSection = "🌙 Sleep (optional)"
    override val replaceSleep = "Replace the old sleep note with the times below"
    override val sleepStart = "Fell asleep"
    override val sleepEnd = "Woke up"
    override val sleepHint = "You can fill in just one. A wake time earlier than the sleep time counts as the next day."
    override val symptomSection = "Symptoms (choose any)"
    override val symptomDetails = "Other symptoms / details"
    override val symptomDetailsHint = "When it started, how long, how often, etc."
    override val medicationField = "Medication"
    override val medicationHint = "Name, dose, time and reaction"
    override val careField = "Medical care"
    override val careHint = "Visits, test results, care given"
    override val notesField = "Notes"
    override val notesHint = "Drinking, mood or other observations"
    override val undoDelete = "Undo delete"
    override val remove = "Remove"
    override val pickFiles = "Choose files"
    override val takePhoto = "Take photo"
    override val attachmentHint = "PDF, JPG, PNG or WebP; up to 10 MB each and 20 per record. Documents are stored encrypted on this phone."
    override val saveRecord = "Save record"
    override val saving = "Saving…"
    override val saveFailed = "Could not save"
    override val discardTitle = "Discard changes?"
    override val discardBody = "This record has unsaved changes."
    override val discard = "Discard"
    override val deleteRecordTitle = "Delete this record?"
    override val deleteRecordBody = "The record and its documents will be deleted from this phone. This can't be undone."
    override val calendar = "Calendar"
    override val listSearch = "List & search"
    override val allMembers = "Everyone"
    override val keyword = "Keyword"
    override val keywordHint = "Symptoms, medication, file names…"
    override val prevMonth = "Previous month"
    override val nextMonth = "Next month"
    override val thisMonth = "This month"
    override val noMatches = "No matching records."
    override val startDate = "Start date"
    override val endDate = "End date"
    override val startAfterEnd = "The start date can't be after the end date."
    override val member = "Family member"
    override val last30Days = "Last 30 days"
    override val sleepRecordsLabel = "sleep records"
    override val sleepNote = "Dates are record dates. A wake time earlier than the sleep time counts as the next day. Records with only one time, or old text notes, have no duration."
    override val noSleepRecords = "No matching sleep records."
    override val security = "Security"
    override val lockOnOpen = "Require unlock when opening the app"
    override val lockSupported = "Uses your fingerprint, face or screen lock."
    override val lockUnsupported = "Set a screen lock on your phone to use this."
    override val privacyNote = "All records and documents are stored encrypted on this phone and never uploaded. Uninstalling the app deletes everything, so export a backup before changing phones or uninstalling."
    override val language = "Language"
    override val followSystem = "Same as phone"
    override val transfer = "Transfer records"
    override val transferEntry = "Backup, new phone, import old data"
    override val transferEntryHint = "Export an encrypted backup and import it on a new phone, or import the old server database."
    override val addMember = "Add family member"
    override val editMember = "Edit family member"
    override val memberName = "Name *"
    override val memberNameHint = "e.g. Me, Mum, Baby"
    override val relationship = "Relationship to me"
    override val relationshipHint = "e.g. Self, Mother, Daughter"
    override val birthday = "Date of birth"
    override val healthNotes = "Health notes"
    override val healthNotesHint = "Allergies, chronic conditions or anything to watch for"
    override val saveMember = "Save family member"
    override val deleteMember = "Delete this family member"
    override val deleteMemberHint = "Only family members with no records can be deleted. After renaming, old records keep the original name."
    override val deleteMemberTitle = "Delete this family member?"
    override val cannotUndo = "This can't be undone."
    override val done = "Done"
    override val notDone = "Not completed"
    override val exportTitle = "Export encrypted backup"
    override val exportHint = "Packs all family members, records and documents into one .chjbackup file, encrypted with a password you choose. Keep it on a computer or cloud drive, or send it to your new phone. A forgotten password can't be recovered."
    override val exportButton = "Export backup file"
    override val importTitle = "Import backup (new phone)"
    override val importHint = "Choose a .chjbackup file and enter its password. It is merged into this phone, and records already here are not imported twice. The Android and iOS versions use the same file."
    override val importButton = "Import backup file"
    override val serverTitle = "Import from old server"
    override val serverHint = "Find the database file on the server (by default /var/lib/child-health/health.sqlite3, or a snapshot in the daily backup folder), copy it to your phone and choose it here. Family members, records and documents are all brought in; accounts and logins are not. Importing again won't create duplicates."
    override val serverButton = "Choose server database file"
    override val importingServer = "Importing old data…"
    override val exporting = "Encrypting and exporting…"
    override val importing = "Decrypting and importing…"
    override val passwordTooShort = "The password needs at least 6 characters."
    override val passwordMismatch = "The passwords don't match."
    override val setBackupPassword = "Set backup password"
    override val enterBackupPassword = "Enter backup password"
    override val password = "Password"
    override val passwordAgain = "Enter it again"
    override val passwordRemember = "Keep this password safe. You need it to import, and it can't be recovered."
    override val openDocument = "Open document"
    override val noViewer = "No app on this phone can open this file."
    override val fromPhotos = "From Photos"
    override val fromFiles = "From Files"
    override val noCamera = "This device has no camera available."
    override val errMemberName = "Please enter a name (up to 100 characters)."
    override val errRelationship = "Relationship can be up to 100 characters."
    override val errHealthNotes = "Health notes can be up to 2000 characters."
    override val errMemberHasRecords = "This family member has records and can't be deleted."
    override val errOccurred = "Please enter a valid date and time."
    override val errChooseMember = "Please choose a family member. If there are none yet, add one in Settings."
    override val errFieldTooLong = "Each field can be up to 4000 characters."
    override val errTooManyFiles = "A record can hold up to 20 documents. Please create another record."
    override val errEmptyFile = "The document is empty."
    override val errFileTooBig = "Each document can be up to 10 MB."
    override val errFileType = "Documents must be PDF, JPG, PNG or WebP, and the file content must match its extension."
    override val errReadFile = "Couldn't read the chosen file."
    override val errWriteFile = "Couldn't write to the chosen location."
    override val errNotBackup = "This isn't a Family Health Record backup file."
    override val errBackupDamaged = "The backup file is damaged."
    override val errBackupIncomplete = "The backup file is incomplete; it may not have finished copying."
    override val errBackupPassword = "Wrong password, or the backup file is damaged."
    override val errBackupNewer = "This backup is from a newer version of the app. Please update first."
    override val errNotSqlite = "This isn't an SQLite database file."
    override val errNoRecordsTable = "This database has no health records table. Please choose health.sqlite3."

    override fun membersCount(n: Int) = "My family ($n)"
    override fun errorWith(message: String) = "Something went wrong: $message"
    override fun saveFailedWith(message: String) = "Could not save: $message"
    override fun cannotOpen(message: String) = "Couldn't open the document: $message"
    override fun legacyName(name: String) = "$name (name on the record)"
    override fun legacySleep(text: String) = "Earlier sleep note: $text"
    override fun documentsCount(n: Int, max: Int) = "Documents ($n / $max)"
    override fun newFile(name: String) = "New: $name"
    override fun monthTitle(year: Int, month: Int) = "${MONTHS[month - 1]} $year"
    override fun jumpToLatest(year: Int, month: Int) = "No matches this month. Go to the latest match, ${MONTHS[month - 1]} $year"
    override fun dayTitle(date: String, weekday: String, n: Int) = "$weekday $date · $n ${if (n == 1) "record" else "records"}"
    override fun total(n: Int) = "$n ${if (n == 1) "record" else "records"}"
    override fun averageLabel(n: Int) = "Average · $n with a duration"
    override fun duration(minutes: Int) = "${minutes / 60} h ${minutes % 60} min"
    override val weekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    override val weekHead = listOf("M", "T", "W", "T", "F", "S", "S")
    override fun symptomLabel(key: String) = when (key) {
        "low_fever" -> "Low fever"; "fever_38" -> "Fever 38°C"; "fever_39" -> "High fever 39°C"
        "vomiting" -> "Vomiting"; "runny_nose" -> "Runny nose"; "cough" -> "Cough"; else -> key
    }
    override fun errMemberExists(name: String) = "There is already a family member called \"$name\". Please choose another name."
    override fun errOpenDb(message: String) = "Couldn't open this database file: $message"
    override fun exportDone(members: Int, records: Int, documents: Int) =
        "Exported $members family members, $records records and $documents documents. Keep the file and the password in separate places."
    override fun importDone(added: Int, documents: Int, skipped: Int, members: Int) =
        "Imported $added records and $documents documents; $skipped were already on this phone and were skipped. $members family members in total."
    override fun serverImportDone(added: Int, documents: Int, skipped: Int, members: Int) =
        "Imported $added records and $documents documents from the old server; $skipped were imported before and were skipped. $members family members in total."
    override fun backupFileName(date: String) = "family-health-record-$date.chjbackup"
    override fun photoName(date: String, n: Long) = "photo-$date-$n.jpg"
}

private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
