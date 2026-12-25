package com.dreamledger.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class WebDavPropfindParserTest {

    @Test
    fun normalizesServerAndFolderUrlsCleanly() {
        assertEquals(
            "https://dav.jianguoyun.com/dav/",
            WebDavPropfindParser.normalizeBaseUrl("dav.jianguoyun.com/dav")
        )
        assertEquals(
            "https://dav.jianguoyun.com/dav/DreamLedger/",
            WebDavPropfindParser.buildFolderUrl("https://dav.jianguoyun.com/dav/", "/DreamLedger/")
        )
    }

    @Test
    fun parsesMultistatusXmlAndSortsJsonBackupsNewestFirst() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/dav/DreamLedger/</d:href>
                <d:propstat>
                  <d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop>
                </d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/DreamLedger/DreamLedger_20261220_090000.json</d:href>
                <d:propstat>
                  <d:prop>
                    <d:getlastmodified>Sun, 20 Dec 2026 09:00:00 GMT</d:getlastmodified>
                    <d:getcontentlength>4096</d:getcontentlength>
                  </d:prop>
                </d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/DreamLedger/DreamLedger_20261224_183000.json</d:href>
                <d:propstat>
                  <d:prop>
                    <d:getlastmodified>Thu, 24 Dec 2026 18:30:00 GMT</d:getlastmodified>
                    <d:getcontentlength>8192</d:getcontentlength>
                  </d:prop>
                </d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/DreamLedger/readme.txt</d:href>
                <d:propstat>
                  <d:prop><d:getcontentlength>120</d:getcontentlength></d:prop>
                </d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        val files = WebDavPropfindParser.parseBackupEntries(
            xml = xml,
            folderUrl = "https://dav.jianguoyun.com/dav/DreamLedger/"
        )

        assertEquals(2, files.size)
        assertEquals("DreamLedger_20261224_183000.json", files[0].fileName)
        assertEquals(
            "https://dav.jianguoyun.com/dav/DreamLedger/DreamLedger_20261224_183000.json",
            files[0].remoteUrl
        )
        assertEquals(8192L, files[0].sizeBytes)
        assertEquals("DreamLedger_20261220_090000.json", files[1].fileName)
    }
}
