package com.smartframelab.wifidoctor

import java.io.InputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64

// Android's USB debugging public-key wire format. A fresh key is used for each session.
// No host private key is persisted or exported.
internal class UsbIdentity {
    private val pair:KeyPair=KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    fun challenge(token:ByteArray):ByteArray {
        require(token.size==20)
        return Signature.getInstance("NONEwithRSA").run {
            initSign(pair.private)
            // DigestInfo for the 20-byte SHA-1 digest supplied by the Android daemon.
            update(byteArrayOf(0x30,0x21,0x30,9,6,5,0x2b,0x0e,3,2,0x1a,5,0,4,20))
            update(token)
            sign()
        }
    }
    fun publicIdentity():ByteArray {
        val key=pair.public as RSAPublicKey
        val n=key.modulus
        fun little(value:BigInteger)=value.toByteArray().reversedArray().copyOf(256)
        val encoded=ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(64).putInt(n.modInverse(BigInteger.ONE.shiftLeft(32)).negate().toInt())
            .put(little(n)).put(little(BigInteger.ONE.shiftLeft(4096).mod(n)))
            .putInt(key.publicExponent.toInt()).array()
        return (Base64.getEncoder().encodeToString(encoded)+" WiFiDoctor@SmartFrameLab\u0000").toByteArray()
    }
}

internal interface AgentWire {
    fun write(bytes:ByteArray)
    fun read(size:Int):ByteArray
}

internal data class Packet(val tag:String,val a:Int,val b:Int,val body:ByteArray=byteArrayOf()) {
    private fun checksum()=body.sumOf { it.toInt() and 255 }
    fun header():ByteArray {
        val op=ByteBuffer.wrap(tag.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).int
        return ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).putInt(op).putInt(a).putInt(b)
            .putInt(body.size).putInt(checksum()).putInt(op.inv()).array()
    }
    companion object {
        fun receive(io:AgentWire):Packet {
            val raw=io.read(24)
            val h=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            val id=h.int
            val a=h.int
            val b=h.int
            val size=h.int
            val sum=h.int
            check(h.int==id.inv() && size in 0..4096)
            val packet=Packet(String(raw,0,4,Charsets.US_ASCII),a,b,if(size==0) byteArrayOf() else io.read(size))
            check(sum==packet.checksum())
            return packet
        }
    }
}

// Only fixed diagnostic requests and the separately confirmed package installer.
internal class AgentTransport(private val io:AgentWire) {
    private fun send(tag:String,a:Int,b:Int,body:ByteArray=byteArrayOf()) {
        io.write(Packet(tag,a,b,body).header())
        if(body.isNotEmpty()) io.write(body)
    }
    private fun authorize(progress:(Int)->Unit) {
        val identity=UsbIdentity()
        send("CNXN",0x01000000,4096,"host::\u0000".toByteArray())
        var reply=Packet.receive(io)
        if(reply.tag=="AUTH" && reply.a==1) {
            send("AUTH",2,0,identity.challenge(reply.body))
            reply=Packet.receive(io)
            if(reply.tag=="AUTH" && reply.a==1) {
                progress(-1)
                send("AUTH",3,0,identity.publicIdentity())
                reply=Packet.receive(io)
            }
        }
        check(reply.tag=="CNXN" && reply.b>=4096)
    }
    fun files(request:FileRequest,progress:(Int)->Unit):String {
        request.input?.let { file ->
            return file.inputStream().use { upload(request.command,it,file.length(),progress) }
        }
        return request.output?.outputStream()?.use {
            receive(request.command,progress,request.max,it)
        } ?: receive(request.command,progress,request.max)
    }

    fun query(item:DisplayQuery,progress:(Int)->Unit)=receive(item.script,progress,item.limit.toLong())

    private fun receive(command:String,progress:(Int)->Unit,limit:Long,out:java.io.OutputStream?=null):String {
        authorize(progress)
        send("OPEN",1,0,("exec:"+command+"\u0000").toByteArray())
        val open=Packet.receive(io)
        check(open.tag=="OKAY" && open.b==1 && open.a>0)
        val bytes=java.io.ByteArrayOutputStream()
        var count=0L
        repeat(1024+(limit/1024).toInt()) {
            val packet=Packet.receive(io)
            check(packet.a==open.a && packet.b==1)
            when(packet.tag) {
                "WRTE" -> {
                    count+=packet.body.size
                    check(count<=limit)
                    (out ?: bytes).write(packet.body)
                    send("OKAY",1,open.a)
                }
                "CLSE" -> {
                    send("CLSE",1,open.a)
                    if(out!=null) { check(count==limit);return "OK" }
                    return bytes.toString("UTF-8").trim()
                }
                else -> error("Invalid diagnostic response")
            }
        }
        error("Response too long")
    }

    fun install(apk:InputStream,size:Long,progress:(Int)->Unit):Boolean {
        require(size in 1..64L*1024*1024)
        return upload("cmd package install -r -S $size",apk,size,progress)=="Success"
    }

    private fun upload(command:String,apk:InputStream,size:Long,progress:(Int)->Unit):String {
        authorize(progress)
        send("OPEN",1,0,"exec:$command\u0000".toByteArray())
        val open=Packet.receive(io)
        check(open.tag=="OKAY" && open.b==1 && open.a>0)
        val remote=open.a
        val buffer=ByteArray(4096)
        var sent=0L
        var percent=-1
        val output=StringBuilder()
        repeat((size/4096).toInt()+80) {
            if(sent<size) {
                val count=apk.read(buffer,0,minOf(size-sent,4096L).toInt())
                check(count>0)
                send("WRTE",1,remote,buffer.copyOf(count))
                sent+=count
                val done=(sent*100/size).toInt()
                if(done!=percent) { progress(done);percent=done }
            }
            val p=Packet.receive(io)
            check(p.a==remote && p.b==1)
            when(p.tag) {
                "OKAY" -> Unit
                "WRTE" -> {
                    if(sent!=size || output.length+p.body.size>8192) return ""
                    output.append(String(p.body))
                    send("OKAY",1,remote)
                }
                "CLSE" -> {
                    send("CLSE",1,remote)
                    return if(sent==size) output.toString().trim() else ""
                }
                else -> return ""
            }
        }
        return ""
    }
}
