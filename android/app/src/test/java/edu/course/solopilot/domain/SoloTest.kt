package edu.course.solopilot.domain

import edu.course.solopilot.service.VoiceLab
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sin
import kotlin.math.PI

class SoloTest {
    private fun tone(freq:Int,length:Int)=ShortArray(length){(6000*sin(2*PI*freq*it/16000)).toInt().toShort()}
    @Test fun noScoreForSilence(){assertTrue(VoiceLab.onset(ShortArray(16000)).contains("不足"))}
    @Test fun distinguishesOnsets(){val vowel=tone(160,10000);assertTrue(VoiceLab.onset(vowel).contains("未检测"));assertTrue(VoiceLab.onset(tone(5200,1600)+vowel).contains("检测到摩擦声后"))}
    @Test fun pcmWave(){val wav=VoiceLab.wave(shortArrayOf(0x1234));assertEquals(46,wav.size);assertEquals("RIFF",String(wav,0,4));assertEquals(0x34,wav[44].toInt());assertEquals(0x12,wav[45].toInt())}
    @Test fun retrievesChineseInSentence(){val entry=KnowledgeEntry("1","打样报价","样品交期三天","手作");assertEquals(listOf(entry),BusinessRules.retrieve("客户想知道样品的交期",listOf(entry)));assertTrue(BusinessRules.retrieve("库存",listOf(entry)).isEmpty())}
    @Test fun validatesInputs(){assertNotNull(BusinessRules.validateMessage("  "));assertNotNull(BusinessRules.validateKnowledge("价目","x".repeat(4001)));assertNull(BusinessRules.validateMessage("怎么报价？"))}
}
