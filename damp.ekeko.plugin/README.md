# damp.ekeko.plugin

Ekeko enables querying and manipulating an Eclipse workspace using applicative logic programs.

Its libraries provide support for answering program queries (e.g., "*is my code bug free?*" or "*does my code follow the prescribed design?*") as well as transforming programs (e.g., "*patch my code as follows*") in a declarative manner.

Ekeko is based on the excellent [core.logic](https://github.com/clojure/core.logic) port to [Clojure](http://clojure.org/) of the applicative logic programming library [Kanren](http://kanren.sourceforge.net/).

Ekeko is meant as the successor to the [SOUL logic program query language](http://soft.vub.ac.be/SOUL/), which still hosts academic papers about logic program querying.


## Installation

Ekeko requires Eclipse 2026-12 (4.38) or later, running on Java 25 or later. The Eclipse IDE for Java Developers package comes with a suitable JRE.

1. Build the update site from the root of this repository, using Maven 3.9 and a JDK 25 (`JAVA_HOME`): 

        mvn package -DskipTests

2. In Eclipse, select *Help > Install New Software... > Add... > Archive...* and choose `damp.ekeko.repository/target/damp.ekeko.repository-<version>.zip`.
3. Select *Ekeko*, which includes the optional [damp.ekeko.visualizer](https://github.com/cderoove/damp.ekeko/tree/master/damp.ekeko.visualizer.plugin) extension. Its dependency Zest is installed from the Eclipse release update site.
4. Accept that the plugins are not signed, and restart Eclipse.

The tests are run by `mvn verify`. They open an Eclipse workbench, and therefore need a display. 

## Usage

1. Select *Ekeko > Include all Projects in Queries*, or include a single project through its context menu.
2. Select *Ekeko > Start nREPL*. This opens the *Ekeko REPL* view on the `damp.ekeko` namespace.
3. Type a query such as `(ekeko* [?m] (ast :MethodDeclaration ?m))` and press Enter.

The view can be reopened through *Ekeko > Open REPL*. Any other [nREPL client](https://nrepl.org/) can be connected to the same server.

For the relations about Soot's whole-program analyses, set the entry point of the program on the Ekeko page of the project's properties and select *Enable Ekeko Soot Analyses* in the context menu of the project. The analyses include the Java library, and take in the order of a minute.

## Documentation

See the [damp.ekeko wiki](https://github.com/cderoove/damp.ekeko/wiki) for information on:  

* [how to get started](https://github.com/cderoove/damp.ekeko/wiki/Getting-Started-with-Ekeko)
* [example queries](https://github.com/cderoove/damp.ekeko/wiki/Example-Ekeko-Queries)

See the [damp.ekeko API documentation](http://cderoove.github.com/damp.ekeko/) for an overview of all relations and functions that are included.

See the following publication for the motivation behind Ekeko and possible applications: 
> [Building Development Tools Interactively using the Ekeko Meta-Programming Library](http://soft.vub.ac.be/Publications/2013/vub-soft-tr-13-22.pdf)<br/> 
> Coen De Roover, Reinout Stevens<br/>
> Proceedings of the IEEE CSMR-WCRE 2014 Software Evolution Week (CSMR-WCRE14), Tool Demo Track, Antwerp (Belgium)

There is also a screencast accompanying this publication:
[![Ekeko Demonstration](http://img.youtube.com/vi/cPehkX5MvFg/0.jpg)](https://www.youtube.com/watch?v=cPehkX5MvFg)


## License  

Copyright © 2012-2014 Ekeko contributors: 

* [Coen De Roover](http://soft.vub.ac.be/~cderoove/): initial design, implementation and documentation
 
* [Carlos Noguera](http://soft.vub.ac.be/soft/members/carlosnoguera): Barista graphical [user interface](http://soft.vub.ac.be/SOUL/home/querying-from-eclipse/running-and-inspecting-a-query/)

* [Reinout Stevens](http://soft.vub.ac.be/soft/members/reinoutstevens): damp.ekeko.workspace.reification 

Distributed under the Eclipse Public License.

Ekeko stands on the shoulders of open source giants.    
Included dependencies:

* Clojure's applicative logic programming library [core.logic](https://github.com/clojure/core.logic/) (Eclipse Public License)
* [Reinout Stevens](http://soft.vub.ac.be/soft/members/reinoutstevens)' regular path expression library [damp.qwal](https://github.com/ReinoutStevens/damp.qwal 
) (Eclipse Public License)
* The intra-procedural JDT-based control flow graph of the Crystal static  analysis framework [edu.cmu.cs.crystal.cfg.eclipse](https://code.google.com/p/crystalsaf/) (LGPL)
* [Tim Molderez](http://ansymo.ua.ac.be/people/tim-molderez)' Clojure/Java object inspector [Inspector Jay](https://github.com/timmolderez/inspector-jay) (BSD 3-Clause license) 
* Sable's Java Optimization Framework [Soot](http://www.sable.mcgill.ca/soot/
) (LGPL)
