grammar Javamm;

@header {
    package pt.up.fe.comp2025;
}

CLASS : 'class' ;
INT : 'int' ;
PUBLIC : 'public' ;
RETURN : 'return' ;

INTEGER : [0] | ([1-9][0-9]*) ;
ID : [a-zA-Z_$] [a-zA-Z_0-9$]* ;

//Comments
COMMENT : '/*' .*? '*/' -> skip ;
LINE_COMMENT : '//' .*? '\n' -> skip ;

WS : [ \t\n\r\f]+ -> skip ;

returnType
    : type
    ;

param
    : type name=ID
    ;

returnStmt
    : 'return' expr ';'
    ;

ifExpr
    : 'if' '(' expr ')' stmt;

elseifExpr
    : 'else if' '(' expr ')' stmt;

elseExpr
    : 'else' stmt;

program
    : stmt + EOF
    | (importDecl)* classDecl EOF
    ;

importDecl
    : 'import' path+=ID ('.' path+=ID)* ';' #ImportStmt
    ;

classDecl
    : 'class' className=ID ('extends' superClass=ID)? '{' varDecl* methodDecl* '}' #ClassStmt
    ;

varDecl locals[boolean isArray=false]
    : type name=ID ';' ('[' ']'{$isArray=true;})?
    ;

type
    :'int' '[' ']' #IntArray
    | 'int' '...'  #InVar
    | 'boolean'   #Boolean
    | 'int'       #Int
    | 'String'    #String
    | ID         #Indentifier
    ;


methodDecl locals[boolean isPublic=false]
    : (PUBLIC {$isPublic=true;})?
        returnType methodName=ID '(' (param (',' param)*)? ')' '{' varDecl* stmt* returnStmt '}'
    | (PUBLIC {$isPublic=true;})?
        'static' 'void' 'main' '(' 'String' '[' ']' args=ID ')' '{' varDecl* stmt* '}'
    ;


stmt
    : expr ';' #ExprStmt
    | '{' (stmt)* '}' #Brackets
    | ifExpr (elseifExpr)* (elseExpr)? #IfStmt
    | 'for' '(' stmt expr ';' expr ')' stmt #ForStmt
    | 'while' '(' expr ')' stmt #WhileStmt
    | var=ID '=' expr ';' #Assignment
    | var=ID '[' expr ']' '=' expr ';' #ArrayAssign
    ;

expr
    : '(' expr ')' #Parentesis
    | 'new' 'int' '[' expr ']' #ArrayDeclaration
    | 'new' className=ID '(' (expr (',' expr)*)? ')' #NewClass
    | expr '[' expr ']' #ArraySubscript
    | className=ID expr #ClassInstantiation
    | expr '.' methodName=ID '(' (expr (',' expr)*)? ')' #FunctionCall
    | expr '.' 'length' #Length
    | 'this' #Object
    | '!' expr #Negation
    | expr op=('*' | '/') expr #BinaryOp
    | expr op=('+' | '-') expr #BinaryOp
    | expr op=('<' | '>') expr #BinaryOp
    | expr op=('<=' | '>=' | '==' | '!=') expr #BinaryOp
    | expr op='&&' expr #BinaryOp
    | expr op='||' expr #BinaryOp
    | INTEGER #Integer
    | 'true' #BooleanId
    | 'false' #BooleanId
    | ID #Identifier
    | ID op=('++' | '--') #Increment
    | '[' expr (',' expr)* ']' #ArrayInit
    ;

