package com.thebluealliance.android.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SectionHeaderTest {
    @get:Rule
    val rule = createComposeRule()

    private val headers =
        listOf(
            SectionHeaderInfo(key = "quals", label = "Qualifications", itemIndex = 0),
            SectionHeaderInfo(key = "playoffs", label = "Playoffs", itemIndex = 10),
        )

    private fun setHeaders() {
        rule.setContent {
            Column {
                SectionHeader(
                    "Qualifications",
                    isStuck = true,
                    allHeaders = headers,
                    onHeaderSelected = {},
                )
                SectionHeader(
                    "Playoffs",
                    isStuck = false,
                    allHeaders = headers,
                    onHeaderSelected = {},
                )
            }
        }
    }

    @Test
    fun onlyTheStuckHeaderOpensTheJumpMenu() {
        setHeaders()
        rule.onNodeWithText("Qualifications").assertHasClickAction()
        rule.onNodeWithText("Playoffs").assertHasNoClickAction()
    }

    @Test
    fun theStuckHeadersMenuListsEverySection() {
        setHeaders()
        rule.onNodeWithText("Qualifications").performClick()
        // The headers plus one menu item each.
        rule.onAllNodesWithText("Playoffs").assertCountEquals(2)
        rule.onAllNodesWithText("Playoffs").filter(hasClickAction()).assertCountEquals(1)
    }
}
