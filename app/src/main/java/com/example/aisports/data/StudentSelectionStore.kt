package com.example.aisports.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SelectedStudent(
    val studentNo: String,
    val studentName: String,
    val classId: Long? = null,
    val className: String = "",
    val gradeName: String = "",
)

data class StudentSelectionState(
    val schoolCode: String = "",
    val selectedStudent: SelectedStudent? = null,
)

class StudentSelectionStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )
    private val _state = MutableStateFlow(readState())

    val state: StateFlow<StudentSelectionState> = _state.asStateFlow()

    fun saveSchoolCode(value: String) {
        val schoolCode = value.trim()
        val current = _state.value
        val schoolChanged = current.schoolCode != schoolCode
        preferences.edit().apply {
            putString(KEY_SCHOOL_CODE, schoolCode)
            if (schoolChanged) {
                remove(KEY_STUDENT_NO)
                remove(KEY_STUDENT_NAME)
                remove(KEY_CLASS_ID)
                remove(KEY_CLASS_NAME)
                remove(KEY_GRADE_NAME)
            }
        }.apply()
        _state.value = StudentSelectionState(
            schoolCode = schoolCode,
            selectedStudent = current.selectedStudent.takeUnless { schoolChanged },
        )
    }

    fun selectStudent(student: SelectedStudent) {
        val normalized = student.copy(
            studentNo = student.studentNo.trim(),
            studentName = student.studentName.trim(),
            className = student.className.trim(),
            gradeName = student.gradeName.trim(),
        )
        require(normalized.studentNo.isNotEmpty()) { "学生学号不能为空" }
        require(normalized.studentName.isNotEmpty()) { "学生姓名不能为空" }
        preferences.edit()
            .putString(KEY_STUDENT_NO, normalized.studentNo)
            .putString(KEY_STUDENT_NAME, normalized.studentName)
            .putLong(KEY_CLASS_ID, normalized.classId ?: 0L)
            .putString(KEY_CLASS_NAME, normalized.className)
            .putString(KEY_GRADE_NAME, normalized.gradeName)
            .apply()
        _state.value = _state.value.copy(selectedStudent = normalized)
    }

    fun clearSelectedStudent() {
        preferences.edit()
            .remove(KEY_STUDENT_NO)
            .remove(KEY_STUDENT_NAME)
            .remove(KEY_CLASS_ID)
            .remove(KEY_CLASS_NAME)
            .remove(KEY_GRADE_NAME)
            .apply()
        _state.value = _state.value.copy(selectedStudent = null)
    }

    private fun readState(): StudentSelectionState {
        val schoolCode = preferences.getString(KEY_SCHOOL_CODE, "").orEmpty().trim()
        val studentNo = preferences.getString(KEY_STUDENT_NO, "").orEmpty().trim()
        val studentName = preferences.getString(KEY_STUDENT_NAME, "").orEmpty().trim()
        val classId = preferences.getLong(KEY_CLASS_ID, 0L).takeIf { it != 0L }
        val className = preferences.getString(KEY_CLASS_NAME, "").orEmpty().trim()
        val gradeName = preferences.getString(KEY_GRADE_NAME, "").orEmpty().trim()
        val student = if (studentNo.isNotEmpty() && studentName.isNotEmpty()) {
            SelectedStudent(
                studentNo = studentNo,
                studentName = studentName,
                classId = classId,
                className = className,
                gradeName = gradeName,
            )
        } else {
            null
        }
        return StudentSelectionState(schoolCode = schoolCode, selectedStudent = student)
    }

    private companion object {
        const val PREFERENCES_NAME = "ai_sports_student_selection"
        const val KEY_SCHOOL_CODE = "school_code"
        const val KEY_STUDENT_NO = "student_no"
        const val KEY_STUDENT_NAME = "student_name"
        const val KEY_CLASS_ID = "class_id"
        const val KEY_CLASS_NAME = "class_name"
        const val KEY_GRADE_NAME = "grade_name"
    }
}
