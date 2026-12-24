package com.lhacenmed.chessreview.platform.chesscom

import com.lhacenmed.chessreview.chess.START_FEN
import org.junit.Assert.assertEquals
import org.junit.Test

class TcnTest {
    @Test fun aBotGameReadsAsTheSitesPgn() {
        // chess.com/game/computer/3326595010, and its moves as the site's PGN gives them
        val tcn = "bsZRsb!Tbs2Usb92gvWOvg8?bs0KsbXHmu6Xbs5QsbOGfHQzHfRJiqzQfHQ0gvJBvKXohg7JHtoxKvxEgw0LtLULdmTCwoCMuC98oEMvmvLEvE8CECJCedCvde48ef8maivn"
        val san = ("Nc3 d6 Nb1 Nf6 Nc3 g6 Nb1 Bg7 Nf3 a6 Ng1 O-O Nc3 e5 Nb1 b5 e3 Bb7 Nc3 Nc6 Nb1 a5 Bxb5 Nb4 Bf1 d5 a3 Nc6 Bb5 Ne7 " +
            "Nf3 d4 Nxe5 Bxg2 Rg1 Qd5 Bd3 Bh3 Nf3 Bg4 Rg3 Nf5 Bxf5 gxf5 Qe2 Ne4 Rg2 Ng5 e4 Rfe8 Rxg4 Nxf3+ Qxf3 fxg4 Qxg4 Rxe4+ " +
            "Qxe4 Qxe4+ Kd1 Qf3+ Ke1 Re8+ Kf1 Re2 Ra2 Qxf2#").split(' ')
        assertEquals(san, tcnGame(START_FEN, tcn).drop(1).map { it.san })
    }

    @Test fun promotionsSayThePieceAndWhichWay() {
        assertEquals(listOf("e7e8q", "e7d8q", "e7f8q", "e7e8n", "e2e1q"), tcnMoves("0~0{0}0^m~"))
    }
}
