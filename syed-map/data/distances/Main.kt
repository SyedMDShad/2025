// Road distances between the 64 district towns, with the app's own Router: see run.sh
import bd.shad.map.route.*
import java.io.*
fun main(a:Array<String>){ val P=File(a[1]).readLines().map{ it.split("\t").let{ q->Triple(q[0],q[1].toDouble(),q[2].toDouble()) } }
 val from=a[2].toInt(); val step=a[3].toInt(); val r=Router(RoadGraph.open(File(a[0])))
 for(i in from until P.size step step) for(j in i+1 until P.size){ val w=r.routes(listOf(LL(P[i].second,P[i].third),LL(P[j].second,P[j].third)),Travel.CAR,null,0).firstOrNull()
  println("$i\t$j\t${if(w==null) "-1\t-1" else "${Math.round(w.meters/100)}\t${Math.round(w.seconds/60)}\t${if(w.ferry)1 else 0}"}") } }
