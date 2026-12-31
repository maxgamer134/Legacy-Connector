package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import javax.xml.bind.JAXBContext;
import javax.xml.bind.Marshaller;
import javax.xml.bind.annotation.XmlAccessType;
import javax.xml.bind.annotation.XmlAccessorType;
import javax.xml.bind.annotation.XmlAttribute;
import javax.xml.bind.annotation.XmlElement;
import javax.xml.bind.annotation.XmlRootElement;
import org.junit.jupiter.api.Test;

/** Java 8's own XML binding, as the bundled files give it back: a class written for it saves its settings and reads them again. */
class JaxbXmlTest {
    @XmlRootElement(name = "Groups")
    @XmlAccessorType(XmlAccessType.FIELD)
    static class Groups {
        @XmlElement(name = "Group")
        private List<Group> groups = new ArrayList<>();
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    static class Group {
        @XmlAttribute(name = "Weight")
        private int weight;
        @XmlElement(name = "Name")
        private String name;
    }

    @Test
    void whatWasWrittenIsRead() throws Exception {
        var one = new Group();
        one.weight = 7;
        one.name = "Tools & more";
        var all = new Groups();
        all.groups.add(one);
        var context = JAXBContext.newInstance(Groups.class);
        var marshaller = context.createMarshaller();
        marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, true);
        var text = new StringWriter();
        marshaller.marshal(all, text);
        assertTrue(text.toString().contains("<Group Weight=\"7\">"), text.toString());
        var read = (Groups) context.createUnmarshaller().unmarshal(new StringReader(text.toString()));
        assertEquals(1, read.groups.size());
        assertEquals(7, read.groups.get(0).weight);
        assertEquals("Tools & more", read.groups.get(0).name);
    }
}
