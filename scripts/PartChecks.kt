import com.sosauce.cinnamon.features.messaging.data.model.*

fun main() {
    fun file(name: String?, mime: String, ext: String? = null) = partName(name,mime,"Attachment",ext)
    check(file(null,"application/octet-stream") == "Attachment.bin")
    check(file("","text/x-vcard") == "Attachment.vcf")
    check(file("https://example.test/a.pdf?x=4","application/pdf","pdf") == "a.pdf")
    check(file("../file\u202E.pdf.exe","application/octet-stream") == "file.pdf.exe")
    check(file("invoice","application/pdf","pdf") == "invoice.pdf")
    check(file(null,"application/x-unknown") == "Attachment (application/x-unknown)")
    check(opaqueSender("x3hx0qnd78m33hylff61m"))
    check(!opaqueSender("user123@example.test"))
    check(!opaqueSender("85005") && !opaqueSender("Google"))
    println("Attachment and sender checks passed")
}
